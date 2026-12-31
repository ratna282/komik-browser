package com.rafiramadhan.komikbrowser.browser

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

data class LocalTextFile(val title: String, val text: String)

class TxtFileException(message: String) : Exception(message)

object TxtFileReader {
    /** Dinaikkan dari 2 MB; pembacaan tetap streaming dan dibatasi agar aman dari OOM. */
    const val MAX_BYTES = 8 * 1024 * 1024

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

    internal fun decode(bytes: ByteArray): String {
        val text = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            isValidUtf8(bytes) -> String(bytes, Charsets.UTF_8)
            looksLikeShiftJis(bytes) -> runCatching { String(bytes, charset("Shift_JIS")) }.getOrElse { String(bytes, Charsets.ISO_8859_1) }
            else -> String(bytes, charset("windows-1252"))
        }
        return text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
    }

    private fun isValidUtf8(bytes: ByteArray): Boolean {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        return runCatching { decoder.decode(java.nio.ByteBuffer.wrap(bytes)); true }.getOrDefault(false)
    }

    private fun looksLikeShiftJis(bytes: ByteArray): Boolean {
        var pairs = 0
        var i = 0
        while (i + 1 < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            val next = bytes[i + 1].toInt() and 0xFF
            val lead = (b in 0x81..0x9F) || (b in 0xE0..0xEF)
            val trail = (next in 0x40..0x7E) || (next in 0x80..0xFC)
            if (lead && trail) {
                pairs++
                i += 2
            } else {
                i++
            }
        }
        if (pairs < 2) return false
        val decoder = runCatching { charset("Shift_JIS").newDecoder() }.getOrNull() ?: return false
        decoder.onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
        decoder.onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        return runCatching { decoder.decode(java.nio.ByteBuffer.wrap(bytes)); true }.getOrDefault(false)
    }

    const val DEFAULT_TITLE = "Teks lokal"
    const val TOO_LARGE = "File terlalu besar (maksimal 8 MB)."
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
