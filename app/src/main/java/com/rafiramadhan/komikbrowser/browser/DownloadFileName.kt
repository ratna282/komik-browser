package com.rafiramadhan.komikbrowser.browser

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

object DownloadFileName {
    private const val MAX_LENGTH = 120
    private const val DEFAULT_NAME = "unduhan"

    private val FILENAME_STAR = Regex("(?i)filename\\*\\s*=\\s*([^;]+)")
    private val FILENAME = Regex("(?i)filename\\s*=\\s*(?:\"((?:\\\\.|[^\"\\\\])*)\"|([^;]*))")
    private val ESCAPED_QUOTE_OR_BACKSLASH = Regex("\\\\([\"\\\\])")
    private val INVALID_CHARS = Regex("[\\u0000-\\u001F\\u007F<>:\"|?*]")

    private val MIME_EXTENSIONS = mapOf(
        "image/jpeg" to "jpg",
        "image/jpg" to "jpg",
        "image/png" to "png",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/svg+xml" to "svg",
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "application/x-zip-compressed" to "zip",
        "application/epub+zip" to "epub",
        "application/x-cbz" to "cbz",
        "application/vnd.comicbook+zip" to "cbz",
        "application/x-rar-compressed" to "rar",
        "application/vnd.rar" to "rar",
        "application/x-cbr" to "cbr",
        "application/vnd.comicbook-rar" to "cbr",
        "text/plain" to "txt",
        "text/html" to "html",
        "application/json" to "json",
        "video/mp4" to "mp4",
        "audio/mpeg" to "mp3",
    )

    fun from(url: String, contentDisposition: String?, mimeType: String?): String =
        sanitize(dispositionFileName(contentDisposition))
            ?: sanitize(urlFileName(url))
            ?: mimeFallback(mimeType)
            ?: DEFAULT_NAME

    private fun dispositionFileName(header: String?): String? {
        if (header.isNullOrBlank()) return null
        FILENAME_STAR.find(header)?.let { match ->
            decodeExtended(match.groupValues[1])?.let { decoded ->
                sanitize(decoded)?.let { return it }
            }
        }
        val match = FILENAME.find(header) ?: return null
        val quoted = match.groups[1]?.value
        if (quoted != null) {
            val unescaped = ESCAPED_QUOTE_OR_BACKSLASH.replace(quoted) { it.groupValues[1] }
            return sanitize(unescaped)
        }
        return sanitize(match.groups[2]?.value)
    }

    private fun decodeExtended(rawValue: String): String? {
        val value = rawValue.trim().trim('"')
        val parts = value.split('\'', limit = 3)
        if (parts.size != 3) return null
        val charset = parts[0].ifBlank { "UTF-8" }
        val encoded = parts[2]
        return runCatching { URLDecoder.decode(encoded.replace("+", "%2B"), charset) }.getOrNull()
    }

    private fun urlFileName(url: String): String? {
        val rawPath = runCatching { URI(url).rawPath }.getOrNull()
            ?: url.substringBefore('#').substringBefore('?')
        val segment = rawPath?.substringAfterLast('/').orEmpty()
        if (segment.isBlank()) return null
        return runCatching {
            URLDecoder.decode(segment.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(segment)
    }

    private fun mimeFallback(mimeType: String?): String? {
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (mime.isNullOrEmpty()) return null
        val extension = MIME_EXTENSIONS[mime] ?: return DEFAULT_NAME
        return "$DEFAULT_NAME.$extension"
    }

    private fun sanitize(candidate: String?): String? {
        if (candidate == null) return null
        var name = candidate.trim()
        if (name.length >= 2 && name.startsWith("\"") && name.endsWith("\"")) {
            name = name.substring(1, name.length - 1)
        }
        name = name.replace('\\', '/').substringAfterLast('/')
        name = INVALID_CHARS.replace(name, "_").trim()
        name = name.trimEnd('.', ' ').trimStart('.')
        if (name.isEmpty()) return null
        if (name.length > MAX_LENGTH) {
            val dot = name.lastIndexOf('.')
            val extension = if (dot > 0 && name.length - dot <= 16) name.substring(dot) else ""
            name = name.take(MAX_LENGTH - extension.length) + extension
        }
        return name
    }
}
