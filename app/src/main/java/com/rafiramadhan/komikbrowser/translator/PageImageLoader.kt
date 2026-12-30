package com.rafiramadhan.komikbrowser.translator

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

open class PageImageLoader(
    private val httpClient: OkHttpClient,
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
        if (hostBlocker(hostOf(url))) {
            throw AiException(BLOCKED_MESSAGE)
        }
        val request = try {
            Request.Builder().url(url).get().apply {
                if (!referer.isNullOrBlank()) header("Referer", referer)
                if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
                if (!cookie.isNullOrBlank()) header("Cookie", cookie)
            }.build()
        } catch (e: IllegalArgumentException) {
            throw AiException(ERROR_MESSAGE)
        }
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw AiException(ERROR_MESSAGE)
                val body = response.body ?: throw AiException(ERROR_MESSAGE)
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
                val headerMime = response.header("Content-Type")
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
    }
}
