package com.rafiramadhan.komikbrowser.adblock

import java.net.URLEncoder

/** Respons pengganti lengkap dengan MIME akurat dan status HTTP. */
data class SurrogatePayload(
    val mimeType: String,
    val encoding: String?,
    val statusCode: Int,
    val reasonPhrase: String,
    val body: ByteArray,
)

/**
 * Surrogate responses untuk menggantikan konten yang diblokir dengan
 * respons yang aman tanpa memicu perilaku sisi client yang merusak.
 *
 * - Script  -> 200 application/javascript berisi komentar noop "blocked"
 * - CSS     -> 200 text/css (kosong atau CSS kosmetik yang valid)
 * - Gambar  -> 200 image/gif|png|jpeg piksel 1x1 transparan
 * - JSON    -> 200 application/json `{}`
 * - Lainnya -> 200 text/plain kosong
 * - Halaman utama (main frame) yang diblokir TIDAK memakai surrogate kosong,
 *   melainkan halaman HTML blokir internal berstatus 403.
 */
class AdblockSurrogates {

    /** Menentukan MIME akurat dari Content-Type atau petunjuk URL. */
    fun surrogateMimeType(contentType: String?, fullUrl: String?): String {
        val normalized = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        when (normalized) {
            "text/javascript", "application/javascript", "application/x-javascript" -> return "application/javascript"
            "text/css" -> return "text/css"
            "image/gif" -> return "image/gif"
            "image/png" -> return "image/png"
            "image/jpeg", "image/jpg" -> return "image/jpeg"
            "application/json", "text/json" -> return "application/json"
        }
        val lower = fullUrl?.lowercase().orEmpty()
        return when {
            lower.endsWith(".js") || lower.contains("/javascript") -> "application/javascript"
            lower.endsWith(".css") || lower.contains("/css") -> "text/css"
            lower.endsWith(".gif") || lower.contains("tracker") || lower.contains("pixel") -> "image/gif"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".json") || lower.contains("/xhr") || lower.contains("/api") -> "application/json"
            else -> "text/plain"
        }
    }

    /** Menghasilkan surrogate response body berdasarkan content type dan URL. */
    fun surrogateResponse(contentType: String?, fullUrl: String?, cosmeticHidingEnabled: Boolean): ByteArray {
        val mime = surrogateMimeType(contentType, fullUrl)
        return when (mime) {
            "application/javascript" -> BLOCKED_JS.toByteArray(Charsets.UTF_8)
            "text/css" -> if (cosmeticHidingEnabled) buildCosmeticCss(fullUrl) else ByteArray(0)
            "image/gif" -> gif1x1Transparent()
            "image/png" -> png1x1Transparent()
            "image/jpeg" -> jpeg1x1Transparent()
            "application/json" -> "{}".toByteArray(Charsets.UTF_8)
            else -> ByteArray(0)
        }
    }

    /** Payload surrogate 200 OK dengan MIME, encoding, dan status yang akurat. */
    fun surrogatePayload(
        contentType: String?,
        fullUrl: String?,
        cosmeticHidingEnabled: Boolean,
    ): SurrogatePayload {
        val mime = surrogateMimeType(contentType, fullUrl)
        val encoding = when (mime) {
            "application/javascript", "text/css", "application/json", "text/plain" -> "utf-8"
            else -> null
        }
        return SurrogatePayload(
            mimeType = mime,
            encoding = encoding,
            statusCode = 200,
            reasonPhrase = "OK",
            body = surrogateResponse(contentType, fullUrl, cosmeticHidingEnabled),
        )
    }

    /** Halaman HTML blokir internal untuk navigasi utama (main frame). */
    fun blockPageHtml(host: String, originalUrl: String, source: String): String {
        val safeHost = escapeHtml(host)
        val sourceCode = source.uppercase().ifBlank { "CUSTOM" }
        val reasonLabel = when (sourceCode) {
            "CUSTOM" -> "Aturan blokir kustom"
            "FILTER_LIST" -> "Filter list"
            "BUILT_IN" -> "Daftar blokir bawaan"
            "DNS" -> "DNS Aman (DoH)"
            "POPUP" -> "Perlindungan popup"
            else -> "Pengaturan blokir"
        }
        val reason = "$reasonLabel ($sourceCode)"
        val encodedHost = URLEncoder.encode(host, "UTF-8")
        val encodedUrl = URLEncoder.encode(originalUrl, "UTF-8")
        val allowHref = "komik-allow://site?host=$encodedHost&url=$encodedUrl"
        return """
            <!DOCTYPE html>
            <html lang="id">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Situs diblokir</title>
            <style>
            * { box-sizing: border-box; }
            body { margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center;
                   padding: 24px; background: #fafafa; color: #1c1b1f;
                   font-family: -apple-system, Roboto, "Segoe UI", sans-serif; }
            main { width: 100%; max-width: 420px; background: #ffffff; border: 1px solid #e5e1e9;
                   border-radius: 20px; padding: 24px; box-shadow: 0 2px 8px rgba(0,0,0,.08); }
            .badge { display: inline-block; padding: 4px 10px; border-radius: 999px; background: #ffdad6;
                     color: #93000a; font-size: 12px; font-weight: 600; margin-bottom: 12px; }
            h1 { margin: 0 0 8px; font-size: 22px; }
            .host { font-size: 15px; font-weight: 600; word-break: break-all; margin: 0 0 8px; }
            p { margin: 0 0 12px; font-size: 14px; line-height: 1.5; color: #49454f; }
            .reason { font-size: 13px; color: #49454f; margin-bottom: 20px; }
            a.btn { display: block; text-align: center; text-decoration: none; padding: 14px 16px;
                    border-radius: 12px; font-size: 15px; font-weight: 600; margin-top: 10px; }
            a.primary { background: #4338ca; color: #ffffff; }
            a.secondary { border: 1px solid #79747e; color: #1c1b1f; }
            </style>
            </head>
            <body>
            <main>
              <div class="badge">Diblokir</div>
              <h1>Situs diblokir</h1>
              <p class="host">$safeHost</p>
              <p>Situs ini diblokir oleh pengaturan blokir iklan &amp; pelacak di Komik Browser.</p>
              <p class="reason">Alasan: $reason</p>
              <a class="btn primary" href="$allowHref">Izinkan situs ini &amp; muat ulang</a>
              <a class="btn secondary" href="komik-back://back">Kembali</a>
            </main>
            </body>
            </html>
        """.trimIndent()
    }

    /** Payload halaman blokir 403 UTF-8 untuk main frame. */
    fun blockPagePayload(host: String, originalUrl: String, source: String): SurrogatePayload =
        SurrogatePayload(
            mimeType = "text/html",
            encoding = "utf-8",
            statusCode = 403,
            reasonPhrase = "Forbidden",
            body = blockPageHtml(host, originalUrl, source).toByteArray(Charsets.UTF_8),
        )

    /** GIF 1x1 transparan dalam byte array. */
    fun gif1x1Transparent(): ByteArray {
        // GIF minimal: header + logical screen descriptor + image descriptor + trailer
        return byteArrayOf(
            0x47, 0x49, 0x46, // "GIF"
            0x38, 0x39, 0x61, // "89a"
            0x01, 0x00, // Logical screen width=1
            0x01, 0x00, // Logical screen height=1
            0x80.toByte(), // Global color table flag + size
            0x00, // Background color index
            0x00, // Pixel aspect ratio
            0x00, // Image separator
            0x01, // LZW minimum code size
            0x00, // Block terminator
            0x3B // Trailer
        )
    }

    /** PNG 1x1 transparan dalam byte array. */
    private fun png1x1Transparent(): ByteArray {
        // PNG minimal valid: signature + IHDR + IEND
        return byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, // PNG signature
            0x00, 0x00, 0x00, 0x0D, // IHDR chunk length
            0x49, 0x48, 0x44, 0x52, // IHDR chunk type
            0x00, 0x00, 0x00, 0x01, // width = 1
            0x00, 0x00, 0x00, 0x01, // height = 1
            0x08, // bit depth = 8
            0x02, // color type = 2 (RGB)
            0x00, 0x00, 0x00, // compression, filter, interlace
            0x90.toByte(), 0x77, 0x5B, 0xCF.toByte(), // IHDR CRC
            0x00, 0x00, 0x00, 0x0C, // IEND chunk length
            0x49, 0x45, 0x4E, 0x44, // IEND chunk type
            0xAE.toByte(), 0x44, 0xAE.toByte(), 0x20 // IEND CRC
        )
    }

    /** JPEG 1x1 transparan dalam byte array. */
    private fun jpeg1x1Transparent(): ByteArray {
        return byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), // SOI
            0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10, // APP0 JFIF
            0x4A, 0x46, 0x49, 0x46, 0x00, // JFIF version
            0x01, 0x01, // X/Y density
            0x00, 0x01, // X/Y density
            0x00, 0x00, // Thumbnail size
            0xFF.toByte(), 0xD9.toByte() // EOI
        )
    }

    /** Membangun CSS kosmetik yang valid untuk halaman tertentu. */
    private fun buildCosmeticCss(fullUrl: String?): ByteArray {
        val host = fullUrl
            ?.lowercase()
            ?.trim()
            ?.removePrefix("https://")
            ?.removePrefix("http://")
            ?.split("/")?.firstOrNull() ?: ""

        val sb = StringBuilder()
        sb.append("#komik-browser-ad-overlay, .komik-browser-ad-overlay { display: none !important; }\n")
        sb.append("#komik-browser-popup-guard { display: none !important; }\n")
        if (host.isNotEmpty()) {
            val safeHost = host.replace(".", "\\.")
            sb.append(".$safeHost-ad { display: none !important; }\n")
            sb.append(".$safeHost-popup { display: none !important; }\n")
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun escapeHtml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    companion object {
        const val BLOCKED_JS = "/* blocked */"
    }
}
