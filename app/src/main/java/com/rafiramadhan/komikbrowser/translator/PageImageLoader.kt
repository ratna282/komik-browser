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
        if (url.startsWith("data:", ignoreCase = true)) {
            return@withContext decodeDataUri(url)
        }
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
                val mime = headerMime ?: mimeFromUrl(url)
                validateFormat(mime, bytes)
                PageImageBytes(bytes, mime)
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException(ERROR_MESSAGE)
        }
    }

    private fun decodeDataUri(url: String): PageImageBytes {
        val comma = url.indexOf(',')
        if (comma < 0) throw AiException(ERROR_MESSAGE)
        val header = url.substring(5, comma)
        val parts = header.split(';').map { it.trim().lowercase() }
        val mime = parts.firstOrNull()?.takeIf { it.startsWith("image/") } ?: throw AiException(ERROR_MESSAGE)
        val payload = url.substring(comma + 1)
        val bytes = try {
            if (parts.contains("base64")) {
                android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
            } else {
                java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.ISO_8859_1)
            }
        } catch (e: Exception) {
            throw AiException(ERROR_MESSAGE)
        }
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) throw AiException(ERROR_MESSAGE)
        validateFormat(mime, bytes)
        return PageImageBytes(bytes, mime)
    }

    private fun validateFormat(mime: String, bytes: ByteArray) {
        if (mime == "image/svg+xml" || mime == "image/svg") throw AiException(UNSUPPORTED_MESSAGE, UNSUPPORTED_CODE)
        if ((mime == "image/gif" || isGif(bytes)) && isAnimatedGif(bytes)) {
            throw AiException(UNSUPPORTED_MESSAGE, UNSUPPORTED_CODE)
        }
    }

    private fun isGif(bytes: ByteArray): Boolean =
        bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()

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
        const val UNSUPPORTED_MESSAGE = "Format gambar tidak didukung."
        const val UNSUPPORTED_CODE = "UNSUPPORTED_FORMAT"

        /** GIF dianggap animasi bila punya >= 2 Graphic Control Extension / image descriptor. */
        fun isAnimatedGif(bytes: ByteArray): Boolean {
            if (bytes.size < 13 || !(bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte())) {
                return false
            }
            var gce = 0
            var i = 0
            while (i + 1 < bytes.size) {
                if (bytes[i] == 0x21.toByte() && bytes[i + 1] == 0xF9.toByte()) gce++
                i++
            }
            return gce >= 2
        }
        val HOTLINK_RETRY_CODES = setOf(401, 403, 404)
    }
}
