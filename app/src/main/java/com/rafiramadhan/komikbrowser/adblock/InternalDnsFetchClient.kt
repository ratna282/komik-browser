package com.rafiramadhan.komikbrowser.adblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.UnknownHostException

data class InterceptedRequest(
    val url: String,
    val method: String,
    val headers: Map<String, String> = emptyMap(),
)

sealed interface FetchOutcome {
    data object Blocked : FetchOutcome

    data class Response(
        val statusCode: Int,
        val headers: Map<String, String>,
        val body: ByteArray,
    ) : FetchOutcome
}

/**
 * Fetches intercepted WebView GET/HEAD requests using addresses resolved via
 * DoH, mimicking a browser-internal resolver. Returns null to fall back to the
 * WebView's own network path.
 *
 * Saat proxy browser aktif (Opsi B), request TIDAK di-pin ke IP direct:
 * pemeriksaan NXDOMAIN/sinkhole DoH tetap dijalankan lebih dulu, lalu request
 * yang diizinkan diteruskan lewat OkHttp yang sudah membawa ProxySelector.
 */
class InternalDnsFetchClient(
    private val resolver: DohDnsResolver,
    private val httpClient: OkHttpClient,
    private val cookieProvider: (String) -> String? = { null },
    private val maxBodyBytes: Int = MAX_BODY_BYTES,
    private val strictModeProvider: () -> Boolean = { false },
    private val proxyActiveProvider: () -> Boolean = { false },
) {
    suspend fun fetch(request: InterceptedRequest, dohUrl: String): FetchOutcome? {
        val method = request.method.uppercase()
        if (method != "GET" && method != "HEAD") return null
        if (request.headers.keys.any { it.equals("Range", ignoreCase = true) }) return null
        val url = request.url.toHttpUrlOrNull() ?: return null
        if (url.scheme != "http" && url.scheme != "https") return null
        val host = url.host.lowercase()
        if (isIpLiteral(host)) return null
        val trimmedDoh = dohUrl.trim()
        if (trimmedDoh.isEmpty()) return null

        val lookup = try {
            resolver.lookup(trimmedDoh, host)
        } catch (e: Exception) {
            if (strictModeProvider()) return FetchOutcome.Blocked
            return null
        }
        if (lookup.blocked) return FetchOutcome.Blocked
        if (lookup.addresses.isEmpty() && !proxyActiveProvider()) return null

        val proxyActive = proxyActiveProvider()
        val client = if (proxyActive) {
            // Jangan pin IP saat proxy aktif: biarkan proxy yang melakukan koneksi.
            httpClient
        } else {
            httpClient.newBuilder()
                .dns(PinnedDns(host, lookup.addresses, trimmedDoh, resolver, strictModeProvider))
                .build()
        }

        val builder = Request.Builder().url(url)
        if (method == "HEAD") {
            builder.head()
        } else {
            builder.get()
        }
        request.headers.forEach { (name, value) ->
            if (!name.equals("Host", ignoreCase = true)) builder.header(name, value)
        }
        if (request.headers.keys.none { it.equals("Cookie", ignoreCase = true) }) {
            cookieProvider(request.url)?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        }
        return withContext(Dispatchers.IO) {
            try {
                client.newCall(builder.build()).execute().use { response ->
                    val body = response.body
                    if (body == null) return@use FetchOutcome.Response(
                        statusCode = response.code,
                        headers = response.headers.toMap(),
                        body = ByteArray(0),
                    )
                    if (body.contentLength() > maxBodyBytes) return@use null
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    val source = body.source()
                    var total = 0
                    while (true) {
                        val read = source.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > maxBodyBytes) return@use null
                        out.write(buffer, 0, read)
                    }
                    FetchOutcome.Response(
                        statusCode = response.code,
                        headers = response.headers.toMap(),
                        body = out.toByteArray(),
                    )
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    private class PinnedDns(
        private val pinnedHost: String,
        private val pinnedAddresses: List<String>,
        private val dohUrl: String,
        private val resolver: DohDnsResolver,
        private val strictModeProvider: () -> Boolean,
    ) : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (hostname.equals(pinnedHost, ignoreCase = true)) {
                return pinnedAddresses.mapNotNull { ip ->
                    runCatching { InetAddress.getByName(ip) }.getOrNull()
                }.ifEmpty { throw UnknownHostException(hostname) }
            }
            val resolved = runCatching {
                runBlocking { resolver.lookup(dohUrl, hostname) }
            }.getOrNull()
            if (resolved == null || resolved.blocked || resolved.addresses.isEmpty()) {
                if (strictModeProvider()) throw UnknownHostException(hostname)
                return Dns.SYSTEM.lookup(hostname)
            }
            return resolved.addresses.mapNotNull { ip ->
                runCatching { InetAddress.getByName(ip) }.getOrNull()
            }.ifEmpty {
                if (strictModeProvider()) throw UnknownHostException(hostname)
                Dns.SYSTEM.lookup(hostname)
            }
        }
    }

    companion object {
        const val MAX_BODY_BYTES = 10 * 1024 * 1024
    }
}

private fun isIpLiteral(host: String): Boolean {
    if (host.contains(':')) return true
    val parts = host.split('.')
    return parts.size == 4 && parts.all { part ->
        part.isNotEmpty() && part.all { it.isDigit() } && (part.toIntOrNull() ?: 256) in 0..255
    }
}
