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
    val isForMainFrame: Boolean = false,
)

sealed interface FetchOutcome {
    data object Blocked : FetchOutcome

    data class Response(
        val statusCode: Int,
        val headers: Map<String, String>,
        val body: ByteArray,
    ) : FetchOutcome
}

/** Memisahkan MIME dasar dan charset dari header Content-Type. */
fun parseContentTypeHeader(raw: String?): Pair<String, String?> {
    if (raw.isNullOrBlank()) return "application/octet-stream" to null
    val mime = raw.substringBefore(';').trim().ifEmpty { "application/octet-stream" }
    val charset = raw.split(';')
        .map { it.trim() }
        .firstOrNull { it.lowercase().startsWith("charset=") }
        ?.substringAfter('=')
        ?.trim()
        ?.trim('"')
        ?.takeIf { it.isNotEmpty() }
    return mime to charset
}

/**
 * Fetches intercepted WebView GET/HEAD requests using addresses resolved via
 * DoH, mimicking a browser-internal resolver. Returns null to fall back to the
 * WebView's own network path.
 *
 * Mode ini EKSPERIMENTAL: halaman dokumen utama, iframe, XHR/API, WebSocket,
 * request non-GET/HEAD, dan path challenge anti-bot selalu dilempar kembali ke
 * WebView (null) agar tidak memicu loop cek robot akibat perbedaan TLS
 * fingerprint antara OkHttp dan Chromium.
 */
class InternalDnsFetchClient(
    private val resolver: DohDnsResolver,
    private val httpClient: OkHttpClient,
    private val cookieProvider: (String) -> String? = { null },
    private val maxBodyBytes: Int = MAX_BODY_BYTES,
    private val strictModeProvider: () -> Boolean = { false },
    private val proxyActiveProvider: () -> Boolean = { false },
    private val cookieSink: (String, String) -> Unit = { _, _ -> },
) {
    suspend fun fetch(request: InterceptedRequest, dohUrl: String): FetchOutcome? {
        if (request.isForMainFrame) return null
        val method = request.method.uppercase()
        if (method != "GET" && method != "HEAD") return null
        val headersLower = request.headers.keys.associateBy { it.lowercase() }
        if ("range" in headersLower || "content-type" in headersLower || "x-requested-with" in headersLower) return null
        if (request.headers.entries.any { (name, value) ->
                name.equals("Upgrade", ignoreCase = true) && value.contains("websocket", ignoreCase = true)
            }
        ) return null
        val fetchDest = request.headers.entries
            .firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }?.value?.trim()?.lowercase()
        if (fetchDest != null && fetchDest in SKIPPED_FETCH_DESTS) return null
        val fetchMode = request.headers.entries
            .firstOrNull { it.key.equals("Sec-Fetch-Mode", ignoreCase = true) }?.value?.trim()?.lowercase()
        if (fetchMode != null && fetchMode in setOf("navigate", "websocket", "cors")) return null
        val accept = request.headers.entries
            .firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value?.lowercase().orEmpty()
        if (accept.contains("text/html")) return null
        if (AntiBotBypassHosts.isChallengeUrl(request.url)) return null
        val url = request.url.toHttpUrlOrNull() ?: return null
        if (url.scheme != "http" && url.scheme != "https") return null
        val host = url.host.lowercase()
        if (isIpLiteral(host)) return null
        if (AntiBotBypassHosts.isChallengeUrl(url.toString())) return null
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
            // Host dan Accept-Encoding dibuang: OkHttp menambahkan Accept-Encoding
            // sendiri dan mendekode gzip secara transparan.
            if (!name.equals("Host", ignoreCase = true) && !name.equals("Accept-Encoding", ignoreCase = true)) {
                builder.header(name, value)
            }
        }
        if (request.headers.keys.none { it.equals("Cookie", ignoreCase = true) }) {
            cookieProvider(request.url)?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        }
        return withContext(Dispatchers.IO) {
            try {
                client.newCall(builder.build()).execute().use { response ->
                    syncCookies(request.url, response.headers.values("Set-Cookie"))
                    val status = response.code
                    if (status == 304) return@use null
                    val cfMitigated = response.header("cf-mitigated").orEmpty().lowercase()
                    val server = response.header("Server").orEmpty().lowercase()
                    if (status >= 400 && (
                            cfMitigated.contains("challenge") ||
                                (server.contains("cloudflare") && (status == 403 || status == 503))
                            )
                    ) {
                        return@use null
                    }
                    val body = response.body
                    if (body == null) return@use FetchOutcome.Response(
                        statusCode = status,
                        headers = sanitizeResponseHeaders(response.headers.toMap()),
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
                        statusCode = status,
                        headers = sanitizeResponseHeaders(response.headers.toMap()),
                        body = out.toByteArray(),
                    )
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun syncCookies(url: String, setCookies: List<String>) {
        setCookies.forEach { cookie ->
            if (cookie.isNotBlank()) runCatching { cookieSink(url, cookie) }
        }
    }

    private fun sanitizeResponseHeaders(headers: Map<String, String>): Map<String, String> =
        headers.filterKeys { key ->
            val lower = key.lowercase()
            lower != "content-encoding" &&
                lower != "content-length" &&
                lower != "transfer-encoding" &&
                lower != "connection" &&
                lower != "keep-alive"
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
        private val SKIPPED_FETCH_DESTS = setOf("document", "iframe", "frame", "embed", "object", "empty", "websocket")
    }
}

private fun isIpLiteral(host: String): Boolean {
    if (host.contains(':')) return true
    val parts = host.split('.')
    return parts.size == 4 && parts.all { part ->
        part.isNotEmpty() && part.all { it.isDigit() } && (part.toIntOrNull() ?: 256) in 0..255
    }
}
