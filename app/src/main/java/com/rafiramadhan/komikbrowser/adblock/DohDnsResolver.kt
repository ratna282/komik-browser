package com.rafiramadhan.komikbrowser.adblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

internal fun dohConnectionErrorMessage(error: Exception): String = when (error) {
    is SSLException ->
        "Sertifikat SSL server DNS tidak valid. Periksa tanggal dan jam perangkat."
    is SocketTimeoutException ->
        "Server DNS kehabisan waktu. Coba lagi sebentar."
    else -> "Gagal menghubungi server DNS."
}

data class DohLookup(val blocked: Boolean, val addresses: List<String>, val ttlSeconds: Long)

class DohDnsResolver(
    httpClient: OkHttpClient,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val client = httpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()
    private val cache = mutableMapOf<String, CacheEntry>()

    private data class CacheEntry(val lookup: DohLookup, val expiresAtMs: Long)

    fun cached(host: String): DohLookup? {
        val key = host.lowercase()
        val entry = synchronized(cache) { cache[key] } ?: return null
        if (entry.expiresAtMs <= clockMs()) {
            synchronized(cache) { cache.remove(key) }
            return null
        }
        return entry.lookup
    }

    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    suspend fun lookup(dohUrl: String, host: String): DohLookup = withContext(Dispatchers.IO) {
        val key = host.lowercase()
        cached(key)?.let { return@withContext it }
        val base = dohUrl.trim().toHttpUrlOrNull()
            ?: throw AdblockException("URL DoH tidak valid.")

        // uBlockDNS (https://my.ublockdns.com/<profileId>) only speaks the
        // standard wire format; dns-json requests there are answered 404.
        // Try wire format first, then fall back to dns-json for providers
        // that only implement the JSON API.
        val wire = tryWireLookup(base, host)
        val parsed = wire ?: jsonLookup(base, host)
        val expires = clockMs() + parsed.ttlSeconds.coerceAtLeast(1L) * 1000L
        synchronized(cache) { cache[key] = CacheEntry(parsed, expires) }
        parsed
    }

    private fun tryWireLookup(base: HttpUrl, host: String): DohLookup? {
        val query = buildWireQuery(host)
        val request = Request.Builder()
            .url(base)
            .header("Accept", "application/dns-message")
            .post(query.toRequestBody("application/dns-message".toMediaType()))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val contentType = response.header("Content-Type")?.lowercase()
                if (contentType != null && !contentType.contains("dns-message")) return null
                val bytes = response.body?.bytes() ?: return null
                parseWireResponse(bytes)
            }
        } catch (e: IOException) {
            null
        }
    }

    private fun jsonLookup(base: HttpUrl, host: String): DohLookup {
        val url = base.newBuilder()
            .addQueryParameter("name", host)
            .addQueryParameter("type", "A")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .get()
            .build()
        val body = try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw AdblockException("Server DNS membalas HTTP ${response.code}.")
                response.body?.string().orEmpty()
            }
        } catch (e: AdblockException) {
            throw e
        } catch (e: IOException) {
            throw AdblockException(dohConnectionErrorMessage(e))
        }
        return parseResponse(body)
    }

    private fun buildWireQuery(host: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun u16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
        val id = (System.nanoTime() and 0xFFFF).toInt()
        u16(id)
        u16(0x0100)
        u16(1)
        u16(0); u16(0); u16(0)
        for (label in host.trim().trimEnd('.').split('.')) {
            if (label.isEmpty()) continue
            val bytes = label.toByteArray(Charsets.UTF_8)
            require(bytes.size in 1..63) { "Label DNS tidak valid." }
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0)
        u16(TYPE_A)
        u16(1)
        return out.toByteArray()
    }

    private fun parseWireResponse(bytes: ByteArray): DohLookup? {
        if (bytes.size < 12) return null
        fun u16(pos: Int): Int = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
        fun u32(pos: Int): Long =
            ((bytes[pos].toLong() and 0xFF) shl 24) or
                ((bytes[pos + 1].toLong() and 0xFF) shl 16) or
                ((bytes[pos + 2].toLong() and 0xFF) shl 8) or
                (bytes[pos + 3].toLong() and 0xFF)
        val rcode = u16(2) and 0x0F
        val qdCount = u16(4)
        val anCount = u16(6)
        var pos = 12
        repeat(qdCount) {
            pos = skipName(bytes, pos) ?: return null
            if (pos + 4 > bytes.size) return null
            pos += 4
        }
        val addresses = mutableListOf<String>()
        var minTtl = Long.MAX_VALUE
        var blocked = rcode == 3
        repeat(anCount) {
            pos = skipName(bytes, pos) ?: return@repeat
            if (pos + 10 > bytes.size) return@repeat
            val type = u16(pos)
            val ttl = u32(pos + 4)
            val rdLength = u16(pos + 8)
            val rdataStart = pos + 10
            if (rdataStart + rdLength > bytes.size) return@repeat
            if (type == TYPE_A && rdLength == 4) {
                if (ttl > 0 && ttl < minTtl) minTtl = ttl
                val ip = (0 until 4).joinToString(".") { (bytes[rdataStart + it].toInt() and 0xFF).toString() }
                if (ip == "0.0.0.0") blocked = true else addresses += ip
            } else if (type == TYPE_AAAA && rdLength == 16) {
                if (ttl > 0 && ttl < minTtl) minTtl = ttl
                val ip = runCatching {
                    InetAddress.getByAddress(bytes.copyOfRange(rdataStart, rdataStart + rdLength)).hostAddress
                }.getOrNull().orEmpty()
                if (ip.isEmpty()) return@repeat
                if (ip == "::" || ip == "0:0:0:0:0:0:0:0") blocked = true else addresses += ip
            }
            pos = rdataStart + rdLength
        }
        if (addresses.isEmpty()) blocked = true
        val ttl = if (minTtl == Long.MAX_VALUE) 60L else minTtl
        return DohLookup(blocked = blocked, addresses = addresses, ttlSeconds = ttl.coerceAtLeast(1L))
    }

    private fun skipName(bytes: ByteArray, start: Int): Int? {
        var pos = start
        var jumped = false
        var jumps = 0
        var resultPos: Int? = null
        while (true) {
            if (pos >= bytes.size) return null
            val len = bytes[pos].toInt() and 0xFF
            when {
                len == 0 -> {
                    if (!jumped) resultPos = pos + 1
                    return resultPos
                }
                len and 0xC0 == 0xC0 -> {
                    if (pos + 1 >= bytes.size) return null
                    if (!jumped) resultPos = pos + 2
                    jumped = true
                    if (++jumps > 10) return null
                    pos = ((len and 0x3F) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
                }
                len and 0xC0 == 0 -> {
                    pos += 1 + len
                    if (pos > bytes.size) return null
                }
                else -> return null
            }
        }
    }

    private fun parseResponse(body: String): DohLookup {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: throw AdblockException("Respons DNS tidak valid.")
        val status = json.optInt("Status", 0)
        val answers = json.optJSONArray("Answer")
        val addresses = mutableListOf<String>()
        var minTtl = Long.MAX_VALUE
        var blocked = status == 3
        if (answers == null || answers.length() == 0) {
            blocked = true
        } else {
            for (i in 0 until answers.length()) {
                val record = answers.optJSONObject(i) ?: continue
                val type = record.optInt("type", 1)
                if (type != 1 && type != 28) continue
                val data = record.optString("data").trim()
                if (data.isEmpty()) continue
                val ttl = record.optLong("TTL", 60L)
                if (ttl > 0 && ttl < minTtl) minTtl = ttl
                if (data == "0.0.0.0" || data == "::" || data == "::0") {
                    blocked = true
                } else {
                    addresses += data
                }
            }
            if (addresses.isEmpty()) blocked = true
        }
        val ttl = if (minTtl == Long.MAX_VALUE) 60L else minTtl
        return DohLookup(blocked = blocked, addresses = addresses, ttlSeconds = ttl.coerceAtLeast(1L))
    }

    private companion object {
        const val TYPE_A = 1
        const val TYPE_AAAA = 28
    }
}
