package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class FilterCacheEntry(
    val url: String,
    val text: String,
    val etag: String? = null,
    val lastModified: String? = null,
    val savedAtMs: Long = 0L,
)

class FilterListCache(private val store: KeyValueStore) {
    fun get(url: String): FilterCacheEntry? {
        val raw = store.getString(key(url)) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            if (json.optString("url") != url) return null
            FilterCacheEntry(
                url = url,
                text = json.optString("text"),
                etag = if (json.isNull("etag")) null else json.optString("etag").takeIf { it.isNotEmpty() },
                lastModified = if (json.isNull("lastModified")) null else json.optString("lastModified").takeIf { it.isNotEmpty() },
                savedAtMs = json.optLong("savedAtMs", 0L),
            )
        }.getOrNull()
    }

    fun save(entry: FilterCacheEntry) {
        val json = JSONObject()
            .put("url", entry.url)
            .put("text", entry.text)
            .put("etag", entry.etag ?: JSONObject.NULL)
            .put("lastModified", entry.lastModified ?: JSONObject.NULL)
            .put("savedAtMs", entry.savedAtMs)
        store.putString(key(entry.url), json.toString())
    }

    fun remove(url: String) {
        store.remove(key(url))
    }

    fun combinedText(urls: List<String>): String =
        urls.mapNotNull { url -> get(url)?.text?.takeIf { it.isNotBlank() } }.joinToString("\n")

    companion object {
        const val PREFIX = "adblock_filter_cache_v1:"
        fun key(url: String): String = PREFIX + url
    }
}

data class FilterUpdateStatus(
    val url: String,
    val ok: Boolean,
    val notModified: Boolean = false,
    val bytes: Long = 0L,
    val message: String? = null,
)

data class FilterUpdateReport(val results: List<FilterUpdateStatus>) {
    val allOk: Boolean get() = results.all { it.ok }
}

class FilterListUpdater(
    private val httpClient: OkHttpClient,
    store: KeyValueStore,
    private val maxBytes: Long = MAX_BYTES,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    val cache = FilterListCache(store)

    suspend fun update(urls: List<String>): FilterUpdateReport {
        val results = urls.map { rawUrl -> updateOne(rawUrl) }
        return FilterUpdateReport(results)
    }

    private suspend fun updateOne(rawUrl: String): FilterUpdateStatus {
        currentCoroutineContext().ensureActive()
        val url = rawUrl.trim()
        val parsed = url.toHttpUrlOrNull()
        if (parsed == null || parsed.scheme != "https") {
            return FilterUpdateStatus(url = url, ok = false, message = "Hanya filter list HTTPS yang didukung.")
        }
        val cached = cache.get(url)
        return try {
            when (val fetched = fetch(url, cached)) {
                FetchResult.NotModified -> FilterUpdateStatus(url = url, ok = true, notModified = true)
                is FetchResult.Success -> {
                    cache.save(
                        FilterCacheEntry(
                            url = url,
                            text = fetched.text,
                            etag = fetched.etag,
                            lastModified = fetched.lastModified,
                            savedAtMs = clockMs(),
                        ),
                    )
                    FilterUpdateStatus(url = url, ok = true, bytes = fetched.bytes)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FilterUpdateStatus(url = url, ok = false, message = e.message ?: "Gagal mengunduh filter list.")
        }
    }

    private sealed interface FetchResult {
        data object NotModified : FetchResult
        data class Success(val text: String, val etag: String?, val lastModified: String?, val bytes: Long) : FetchResult
    }

    private suspend fun fetch(url: String, cached: FilterCacheEntry?): FetchResult =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/plain,*/*")
                .apply {
                    cached?.etag?.takeIf { it.isNotBlank() }?.let { header("If-None-Match", it) }
                    cached?.lastModified?.takeIf { it.isNotBlank() }?.let { header("If-Modified-Since", it) }
                }
                .build()
            val call = httpClient.newCall(request)
            continuation.invokeOnCancellation {
                runCatching { call.cancel() }
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { resp ->
                            when {
                                resp.code == 304 -> {
                                    if (continuation.isActive) continuation.resume(FetchResult.NotModified)
                                }
                                resp.code !in 200..299 -> {
                                    if (continuation.isActive) {
                                        continuation.resumeWithException(IOException("Server filter list membalas HTTP ${resp.code}."))
                                    }
                                }
                                else -> {
                                    val body = resp.body ?: throw IOException("Respons filter list kosong.")
                                    if (body.contentLength() > maxBytes) {
                                        throw IOException("Filter list melebihi batas ${maxBytes / (1024 * 1024)} MB.")
                                    }
                                    val source = body.source()
                                    val out = ByteArrayOutputStream()
                                    val buffer = ByteArray(8 * 1024)
                                    var total = 0L
                                    while (true) {
                                        val read = source.read(buffer, 0, buffer.size)
                                        if (read == -1) break
                                        total += read
                                        if (total > maxBytes) {
                                            throw IOException("Filter list melebihi batas ${maxBytes / (1024 * 1024)} MB.")
                                        }
                                        out.write(buffer, 0, read)
                                    }
                                    val text = out.toByteArray().toString(Charsets.UTF_8)
                                    if (continuation.isActive) {
                                        continuation.resume(
                                            FetchResult.Success(
                                                text = text,
                                                etag = resp.header("ETag"),
                                                lastModified = resp.header("Last-Modified"),
                                                bytes = total,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }

    companion object {
        const val MAX_BYTES: Long = 10L * 1024 * 1024
    }
}
