package com.rafiramadhan.komikbrowser.translator

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

open class PageImageLoader(
    private val httpClient: OkHttpClient,
    private val urlBlocker: (String) -> Boolean = { false },
    private val hostBlocker: (String) -> Boolean = { false },
) {
    open suspend fun load(
        url: String,
        referer: String?,
        userAgent: String?,
        cookie: String?,
    ): PageImageBytes = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw AiException(ERROR_MESSAGE)
        }
        if (hostBlocker(hostOf(url)) || urlBlocker(url)) {
            throw AiException(BLOCKED_MESSAGE, BLOCKED_ADBLOCK_CODE)
        }
        fun buildRequest(withReferer: String?): Request {
            return try {
                Request.Builder().url(url).get().apply {
                    if (!withReferer.isNullOrBlank()) header("Referer", withReferer)
                    if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
                    if (!cookie.isNullOrBlank()) header("Cookie", cookie)
                }.build()
            } catch (e: IllegalArgumentException) {
                throw AiException(ERROR_MESSAGE)
            }
        }
        try {
            var response: Response = httpClient.newCall(buildRequest(referer)).execute()
            if (!response.isSuccessful && !referer.isNullOrBlank() && response.code in HOTLINK_RETRY_CODES) {
                response.close()
                response = httpClient.newCall(buildRequest(null)).execute()
            }
            response.use { resp ->
                if (!resp.isSuccessful) throw AiException(ERROR_MESSAGE)
                val body = resp.body ?: throw AiException(ERROR_MESSAGE)
                if (body.contentLength() > MAX_BYTES) throw AiException(ERROR_MESSAGE)
                val source = body.source()
                val buffer = okio.Buffer()
                var total = 0L
                while (true) {
                    val read = source.read(buffer, 8 * 1024L)
                    if (read == -1L) break
                    total += read
                    if (total > MAX_BYTES) throw AiException(ERROR_MESSAGE)
                }
                val bytes = buffer.readByteArray()
                if (bytes.isEmpty() || bytes.size > MAX_BYTES) throw AiException(ERROR_MESSAGE)
                val headerMime = resp.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase()
                    ?.takeIf { it.isNotEmpty() }
                PageImageBytes(bytes, headerMime ?: mimeFromUrl(url))
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException(ERROR_MESSAGE)
        }
    }

    private fun mimeFromUrl(url: String): String = when {
        url.contains(".png", ignoreCase = true) -> "image/png"
        url.contains(".webp", ignoreCase = true) -> "image/webp"
        url.contains(".gif", ignoreCase = true) -> "image/gif"
        else -> "image/jpeg"
    }

    private fun hostOf(url: String): String =
        runCatching { java.net.URI(url).host }.getOrNull().orEmpty().lowercase()

    companion object {
        const val MAX_BYTES = 15 * 1024 * 1024
        const val ERROR_MESSAGE = "Gagal mengunduh gambar halaman."
        const val BLOCKED_MESSAGE = "Gambar diblokir oleh pengaturan adblock."
        const val BLOCKED_ADBLOCK_CODE = "BLOCKED_ADBLOCK"
        val HOTLINK_RETRY_CODES = setOf(401, 403, 404)
    }
}
