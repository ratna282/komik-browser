package com.rafiramadhan.komikbrowser.proxy

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLSocketFactory
import kotlin.concurrent.thread

/**
 * Local HTTP CONNECT bridge on 127.0.0.1 that forwards WebView traffic to an
 * upstream HTTP/HTTPS/SOCKS5 proxy (including authentication). Only loopback
 * clients are accepted and every socket is closed on stop().
 */
class LocalProxyBridge(
    private val config: ProxyConfig,
    private val connectTimeoutMs: Int = 8000,
) {
    @Volatile private var running = false
    @Volatile private var server: ServerSocket? = null
    private val sockets = CopyOnWriteArrayList<Socket>()
    private var acceptThread: Thread? = null

    val isRunning: Boolean get() = running

    val localAddress: InetAddress? get() = server?.inetAddress

    fun start(): Int {
        synchronized(this) {
            if (running) return server!!.localPort
            val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            server = socket
            running = true
            acceptThread = thread(isDaemon = true, name = "local-proxy-bridge") {
                acceptLoop(socket)
            }
            return socket.localPort
        }
    }

    fun stop() {
        synchronized(this) {
            running = false
            runCatching { server?.close() }
            server = null
            sockets.forEach { runCatching { it.close() } }
            sockets.clear()
            acceptThread = null
        }
    }

    fun shouldAccept(address: InetAddress): Boolean = address.isLoopbackAddress

    private fun acceptLoop(serverSocket: ServerSocket) {
        while (running && !serverSocket.isClosed) {
            val client = try {
                serverSocket.accept()
            } catch (e: Exception) {
                break
            }
            sockets += client
            if (!shouldAccept(client.inetAddress)) {
                runCatching { client.close() }
                continue
            }
            thread(isDaemon = true, name = "local-proxy-client") { handleClient(client) }
        }
    }

    private fun handleClient(client: Socket) {
        var upstream: Socket? = null
        try {
            client.soTimeout = connectTimeoutMs
            val header = readHeaderBlock(client.getInputStream()) ?: return
            val requestLine = header.substringBefore("\r\n")
            val parts = requestLine.split(" ")
            if (parts.size < 2 || !parts[0].equals("CONNECT", ignoreCase = true)) {
                writeAll(client, "HTTP/1.1 405 Method Not Allowed\r\nConnection: close\r\n\r\n")
                return
            }
            val authority = parts[1]
            val split = authority.lastIndexOf(':')
            if (split <= 0) {
                writeAll(client, "HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n")
                return
            }
            val targetHost = authority.substring(0, split).trim('[', ']')
            val targetPort = authority.substring(split + 1).toIntOrNull()
            if (targetHost.isBlank() || targetPort == null || targetPort !in 1..65535) {
                writeAll(client, "HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n")
                return
            }
            upstream = try {
                connectViaUpstream(config, targetHost, targetPort, connectTimeoutMs)
            } catch (e: Exception) {
                writeAll(client, "HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n")
                return
            }
            sockets += upstream
            client.soTimeout = 0
            writeAll(client, "HTTP/1.1 200 Connection Established\r\n\r\n")
            relay(client, upstream)
        } catch (_: Exception) {
        } finally {
            runCatching { client.close() }
            upstream?.let { runCatching { it.close() } }
            sockets.remove(client)
            upstream?.let { sockets.remove(it) }
        }
    }

    private fun relay(client: Socket, upstream: Socket) {
        val toUpstream = thread(isDaemon = true, name = "local-proxy-up") {
            pump(client, upstream)
        }
        pump(upstream, client)
        toUpstream.join(5000)
    }

    private fun pump(from: Socket, to: Socket) {
        try {
            val input = from.getInputStream()
            val output = to.getOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                output.flush()
            }
        } catch (_: Exception) {
        } finally {
            runCatching { to.shutdownOutput() }
        }
    }

    private fun writeAll(socket: Socket, text: String) {
        socket.getOutputStream().write(text.toByteArray(Charsets.ISO_8859_1))
        socket.getOutputStream().flush()
    }

    private fun readHeaderBlock(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var matched = 0
        while (out.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b < 0) return null
            out.write(b)
            when {
                b == '\r'.code && (matched == 0 || matched == 2) -> matched++
                b == '\n'.code && (matched == 1 || matched == 3) -> {
                    matched++
                    if (matched == 4) return out.toString(Charsets.ISO_8859_1.name())
                }
                else -> matched = 0
            }
        }
        return null
    }

    companion object {
        private const val MAX_HEADER_BYTES = 32 * 1024

        fun connectViaUpstream(
            config: ProxyConfig,
            targetHost: String,
            targetPort: Int,
            timeoutMs: Int = 8000,
        ): Socket {
            val raw = Socket()
            raw.connect(InetSocketAddress(config.host.trim(), config.port), timeoutMs)
            raw.soTimeout = timeoutMs
            raw.tcpNoDelay = true
            val socket = if (config.type == ProxyType.HTTPS) {
                val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw, config.host.trim(), config.port, true) as javax.net.ssl.SSLSocket
                ssl.soTimeout = timeoutMs
                ssl.startHandshake()
                ssl
            } else {
                raw
            }
            try {
                when (config.type) {
                    ProxyType.SOCKS5 -> socks5Connect(socket, config, targetHost, targetPort)
                    ProxyType.HTTP, ProxyType.HTTPS -> httpConnect(socket, config, targetHost, targetPort)
                }
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
            socket.soTimeout = 0
            return socket
        }

        private fun httpConnect(socket: Socket, config: ProxyConfig, targetHost: String, targetPort: Int) {
            val authority = "$targetHost:$targetPort"
            val builder = StringBuilder()
                .append("CONNECT ").append(authority).append(" HTTP/1.1\r\n")
                .append("Host: ").append(authority).append("\r\n")
                .append("Proxy-Connection: Keep-Alive\r\n")
            val user = config.username
            if (!user.isNullOrEmpty()) {
                val token = Base64.getEncoder().encodeToString("$user:${config.password.orEmpty()}".toByteArray(Charsets.UTF_8))
                builder.append("Proxy-Authorization: Basic ").append(token).append("\r\n")
            }
            builder.append("\r\n")
            socket.getOutputStream().write(builder.toString().toByteArray(Charsets.ISO_8859_1))
            socket.getOutputStream().flush()

            val statusLine = readLine(socket.getInputStream())
            val code = statusLine.split(" ").getOrNull(1)?.toIntOrNull()
            if (code == null) throw IllegalStateException("Respons proxy tidak valid.")
            if (code == 407 || code == 401) throw IllegalStateException("Autentikasi proxy gagal.")
            if (code !in 200..299) throw IllegalStateException("Proxy menolak koneksi (kode $code).")
            while (true) {
                val line = readLine(socket.getInputStream())
                if (line.isEmpty()) break
            }
        }

        private fun socks5Connect(socket: Socket, config: ProxyConfig, targetHost: String, targetPort: Int) {
            val input = socket.getInputStream()
            val output = socket.getOutputStream()
            val hasAuth = !config.username.isNullOrEmpty()
            val methods = if (hasAuth) byteArrayOf(0x05, 0x02, 0x00, 0x02) else byteArrayOf(0x05, 0x01, 0x00)
            output.write(methods)
            output.flush()
            val choice = readExact(input, 2)
            if (choice[0].toInt() != 0x05) throw IllegalStateException("Respons SOCKS5 tidak valid.")
            when (choice[1].toInt() and 0xFF) {
                0x00 -> Unit
                0x02 -> {
                    val user = config.username.orEmpty().toByteArray(Charsets.UTF_8)
                    val pass = config.password.orEmpty().toByteArray(Charsets.UTF_8)
                    if (user.size > 255 || pass.size > 255) throw IllegalStateException("Kredensial proxy terlalu panjang.")
                    val auth = ByteArrayOutputStream()
                    auth.write(0x01)
                    auth.write(user.size)
                    auth.write(user)
                    auth.write(pass.size)
                    auth.write(pass)
                    output.write(auth.toByteArray())
                    output.flush()
                    val reply = readExact(input, 2)
                    if (reply[1].toInt() != 0x00) throw IllegalStateException("Autentikasi proxy gagal.")
                }
                else -> throw IllegalStateException("Proxy SOCKS5 menolak metode autentikasi.")
            }
            val request = ByteArrayOutputStream()
            request.write(0x05)
            request.write(0x01)
            request.write(0x00)
            val ipv4 = parseIpv4(targetHost)
            if (ipv4 != null) {
                request.write(0x01)
                request.write(ipv4)
            } else {
                val domain = targetHost.toByteArray(Charsets.UTF_8)
                if (domain.size > 255) throw IllegalStateException("Domain target terlalu panjang.")
                request.write(0x03)
                request.write(domain.size)
                request.write(domain)
            }
            request.write((targetPort shr 8) and 0xFF)
            request.write(targetPort and 0xFF)
            output.write(request.toByteArray())
            output.flush()
            val head = readExact(input, 4)
            if (head[0].toInt() != 0x05) throw IllegalStateException("Respons SOCKS5 tidak valid.")
            if (head[1].toInt() != 0x00) throw IllegalStateException("Permintaan CONNECT ditolak proxy (kode ${head[1].toInt() and 0xFF}).")
            val addrLen = when (head[3].toInt() and 0xFF) {
                0x01 -> 4
                0x03 -> readExact(input, 1)[0].toInt() and 0xFF
                0x04 -> 16
                else -> throw IllegalStateException("Alamat balasan SOCKS5 tidak dikenal.")
            }
            readExact(input, addrLen + 2)
        }

        private fun parseIpv4(host: String): ByteArray? {
            val parts = host.split('.')
            if (parts.size != 4) return null
            val bytes = ByteArray(4)
            for (i in parts.indices) {
                val value = parts[i].toIntOrNull() ?: return null
                if (value !in 0..255) return null
                bytes[i] = value.toByte()
            }
            return bytes
        }

        private fun readExact(input: InputStream, count: Int): ByteArray {
            val buffer = ByteArray(count)
            var read = 0
            while (read < count) {
                val n = input.read(buffer, read, count - read)
                if (n < 0) throw SocketException("Koneksi proxy terputus.")
                read += n
            }
            return buffer
        }

        private fun readLine(input: InputStream): String {
            val out = ByteArrayOutputStream()
            while (out.size() < 8192) {
                val b = input.read()
                if (b < 0) break
                if (b == '\n'.code) break
                if (b != '\r'.code) out.write(b)
            }
            return out.toString(Charsets.ISO_8859_1.name())
        }
    }
}
