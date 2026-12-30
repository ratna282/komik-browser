package com.rafiramadhan.komikbrowser.adblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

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
            throw AdblockException("Gagal menghubungi server DNS.")
        }
        val parsed = parseResponse(body)
        val expires = clockMs() + parsed.ttlSeconds.coerceAtLeast(1L) * 1000L
        synchronized(cache) { cache[key] = CacheEntry(parsed, expires) }
        parsed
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
}
