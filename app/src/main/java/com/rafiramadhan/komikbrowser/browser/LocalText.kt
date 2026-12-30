package com.rafiramadhan.komikbrowser.browser

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

data class LocalTextFile(val title: String, val text: String)

class TxtFileException(message: String) : Exception(message)

object TxtFileReader {
    const val MAX_BYTES = 2 * 1024 * 1024

    fun read(context: Context, uriString: String): LocalTextFile {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: throw TxtFileException(UNSUPPORTED)
        return when (uri.scheme?.lowercase()) {
            "content" -> {
                val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: DEFAULT_TITLE
                val bytes = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { readLimited(it) }
                }.getOrNull() ?: throw TxtFileException(READ_FAILED)
                LocalTextFile(name, decode(bytes))
            }
            "file" -> {
                val file = uri.path?.let { File(it) } ?: throw TxtFileException(UNSUPPORTED)
                if (!file.isFile) throw TxtFileException(NOT_FOUND)
                if (file.length() > MAX_BYTES) throw TxtFileException(TOO_LARGE)
                val bytes = runCatching { readLimited(file.inputStream()) }.getOrNull()
                    ?: throw TxtFileException(READ_FAILED)
                LocalTextFile(file.name.ifBlank { DEFAULT_TITLE }, decode(bytes))
            }
            else -> throw TxtFileException(UNSUPPORTED)
        }
    }

    fun readFromStream(input: InputStream, title: String): LocalTextFile {
        val bytes = runCatching { readLimited(input) }.getOrNull() ?: throw TxtFileException(READ_FAILED)
        return LocalTextFile(title.ifBlank { DEFAULT_TITLE }, decode(bytes))
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_BYTES) throw TxtFileException(TOO_LARGE)
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): String =
        bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')

    const val DEFAULT_TITLE = "Teks lokal"
    const val TOO_LARGE = "File terlalu besar (maksimal 2 MB)."
    const val NOT_FOUND = "File tidak ditemukan."
    const val READ_FAILED = "Gagal membaca file teks."
    const val UNSUPPORTED = "Format file tidak didukung. Pilih file .txt."
    const val MIME_TYPES = "text/plain"
}

object LocalTextHtml {
    fun escapeHtml(text: String): String = buildString(text.length + 16) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    fun readerHtml(text: String): String = buildString {
        append("<!doctype html><html><head><meta charset=\"utf-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        append("<style>body{margin:0;padding:16px;background:#ffffff;color:#111111;}")
        append("pre{white-space:pre-wrap;word-wrap:break-word;font-family:serif;font-size:18px;line-height:1.6;margin:0;}")
        append("</style></head><body><pre id=\"kb-plain-text\">")
        append(escapeHtml(text))
        append("</pre></body></html>")
    }

    fun localTabUrl(id: String): String = "txt://lokal/$id"
}
