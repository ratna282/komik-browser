package com.rafiramadhan.komikbrowser.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class LocalProxyBridgeTest {
    private class FakeUpstreamProxy(
        private val requireAuth: String? = null,
    ) {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val requests = CopyOnWriteArrayList<String>()
        private val relaySockets = CopyOnWriteArrayList<Socket>()
        private var acceptThread: Thread? = null

        fun start() {
            acceptThread = thread(isDaemon = true) {
                while (!server.isClosed) {
                    val client = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) { handle(client) }
                }
            }
        }

        private fun handle(client: Socket) {
            runCatching {
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.ISO_8859_1))
                val requestLine = reader.readLine() ?: return
                val headers = mutableListOf<String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    headers += line
                }
                requests += (listOf(requestLine) + headers).joinToString("\n")
                if (requireAuth != null && headers.none { it.equals("Proxy-Authorization: Basic $requireAuth", ignoreCase = true) }) {
                    client.getOutputStream().write("HTTP/1.1 407 Proxy Authentication Required\r\n\r\n".toByteArray())
                    client.getOutputStream().flush()
                    client.close()
                    return
                }
                val authority = requestLine.split(" ").getOrNull(1) ?: return
                val parts = authority.split(":")
                val targetHost = parts[0]
                val targetPort = parts.getOrNull(1)?.toIntOrNull() ?: 443
                val origin = Socket(targetHost, targetPort)
                relaySockets += origin
                client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                client.getOutputStream().flush()
                val up = thread(isDaemon = true) { pump(client, origin) }
                pump(origin, client)
                up.join(2000)
            }
        }

        private fun pump(from: Socket, to: Socket) {
            runCatching {
                val buffer = ByteArray(4096)
                val input = from.getInputStream()
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    to.getOutputStream().write(buffer, 0, read)
                    to.getOutputStream().flush()
                }
            }
            runCatching { to.shutdownOutput() }
        }

        fun close() {
            runCatching { server.close() }
            relaySockets.forEach { runCatching { it.close() } }
        }
    }

    private fun readStatusLine(socket: Socket): String {
        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
        val line = reader.readLine()
        while (true) {
            val header = reader.readLine() ?: break
            if (header.isEmpty()) break
        }
        return line
    }

    @Test fun bindsLoopbackEphemeralPortAndForwardsConnectWithAuth() {
        val upstream = FakeUpstreamProxy(requireAuth = "dTpw")
        upstream.start()
        val echoServer = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val echoThread = thread(isDaemon = true) {
            runCatching {
                val s = echoServer.accept()
                s.getOutputStream().write("pong".toByteArray())
                s.getOutputStream().flush()
                s.close()
            }
        }
        val bridge = LocalProxyBridge(
            ProxyConfig(
                id = "p1",
                name = "Up",
                type = ProxyType.HTTP,
                host = "127.0.0.1",
                port = upstream.server.localPort,
                username = "u",
                password = "p",
            ),
        )
        try {
            val port = bridge.start()
            assertTrue(port > 0)
            assertTrue(bridge.localAddress!!.isLoopbackAddress)
            assertTrue(bridge.isRunning)

            Socket("127.0.0.1", port).use { client ->
                client.soTimeout = 5000
                client.getOutputStream().write(
                    "CONNECT 127.0.0.1:${echoServer.localPort} HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n".toByteArray(),
                )
                client.getOutputStream().flush()
                val status = readStatusLine(client)
                assertTrue(status.contains("200"))
                val response = client.getInputStream().readBytes()
                assertEquals("pong", response.toString(Charsets.UTF_8))
            }
            echoThread.join(2000)
            assertTrue(upstream.requests.any { it.contains("CONNECT 127.0.0.1:${echoServer.localPort}") })
            assertTrue(upstream.requests.any { it.contains("Proxy-Authorization: Basic dTpw") })
        } finally {
            bridge.stop()
            upstream.close()
            runCatching { echoServer.close() }
        }
    }

    @Test fun stopClosesListenerAndRestartUsesFreshLoopbackPort() {
        val bridge = LocalProxyBridge(
            ProxyConfig(id = "p1", name = "Up", type = ProxyType.HTTP, host = "127.0.0.1", port = 9),
        )
        val first = bridge.start()
        assertTrue(bridge.isRunning)
        bridge.stop()
        assertFalse(bridge.isRunning)
        val failed = runCatching { Socket("127.0.0.1", first).close() }.isFailure
        assertTrue(failed)

        val second = bridge.start()
        assertTrue(second > 0)
        assertNotEquals(first, second)
        bridge.stop()
    }

    @Test fun rejectsNonLoopbackClientAddresses() {
        val bridge = LocalProxyBridge(
            ProxyConfig(id = "p1", name = "Up", type = ProxyType.HTTP, host = "127.0.0.1", port = 9),
        )
        assertTrue(bridge.shouldAccept(InetAddress.getByName("127.0.0.1")))
        assertTrue(bridge.shouldAccept(InetAddress.getByName("::1")))
        assertFalse(bridge.shouldAccept(InetAddress.getByName("10.0.0.2")))
    }

    @Test fun upstreamConnectFailureStillReleasesClientSocket() {
        val dead = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val deadPort = dead.localPort
        dead.close()
        val bridge = LocalProxyBridge(
            ProxyConfig(id = "p1", name = "Up", type = ProxyType.HTTP, host = "127.0.0.1", port = deadPort),
        )
        try {
            val port = bridge.start()
            Socket("127.0.0.1", port).use { client ->
                client.soTimeout = 5000
                client.getOutputStream().write("CONNECT example.com:443 HTTP/1.1\r\nHost: example.com\r\n\r\n".toByteArray())
                client.getOutputStream().flush()
                val line = readStatusLine(client)
                assertTrue(line.contains("502"))
            }
        } finally {
            bridge.stop()
        }
    }
}
