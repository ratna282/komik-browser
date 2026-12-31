package com.rafiramadhan.komikbrowser.adblock

import okio.ByteString

/**
 * Surrogate responses untuk menggantikan konten yang diblokir dengan
 * respons yang aman (empty/text/plain/1x1 pixel) tanpa memicu perilaku
 * sisi client yang merusak.
 *
 * - Script (.js / Sec-Fetch-Dest script)  -> 200 OK body kosong (JS noop)
 * - Stylesheet (.css)                     -> 200 OK text/css kosong
 * - Pixel/gambar tracker                 -> 200 OK GIF 1x1 transparan
 * - JSON / XHR / lainnya                 -> 204 No Content
 */
class AdblockSurrogates {

    /** Menghasilkan surrogate response body berdasarkan content type dan URL. */
    fun surrogateResponse(contentType: String?, fullUrl: String?, cosmeticHidingEnabled: Boolean): ByteArray {
        val cssHiding = if (cosmeticHidingEnabled) buildCosmeticCss(fullUrl) else ByteArray(0)

        return when (contentType) {
            "text/javascript", "application/javascript" -> ByteArray(0)
            "text/css" -> cssHiding
            "image/gif" -> gif1x1Transparent()
            "image/png" -> png1x1Transparent()
            "image/jpeg" -> jpeg1x1Transparent()
            else -> when {
                fullUrl == null -> ByteArray(0)
                fullUrl.lowercase().endsWith(".js") -> ByteArray(0)
                fullUrl.lowercase().endsWith(".css") -> cssHiding
                fullUrl.lowercase().endsWith(".gif") ||
                    fullUrl.contains("tracker") ||
                    fullUrl.contains("pixel") -> gif1x1Transparent()
                fullUrl.lowercase().endsWith(".json") ||
                    fullUrl.contains("/xhr") ||
                    fullUrl.contains("/api") -> ByteArray(0)
                else -> ByteArray(0)
            }
        }
    }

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

    /** Membangun CSS kosmetik hiding untuk halaman tertentu. */
    private fun buildCosmeticCss(fullUrl: String?): ByteArray {
        val host = fullUrl
            ?.lowercase()
            ?.trim()
            ?.removePrefix("https://")
            ?.split("/")[0] ?: ""

        if (host.isEmpty()) return ByteArray(0)

        val sb = StringBuilder()
        sb.append("#@#.komik-browser-ad-overlay {\n  display: none !important;\n}\n")
        sb.append("#@#.komik-browser-popup-guard {\n  display: none !important;\n}\n")

        if (host.isNotEmpty()) {
            sb.append("#@#.")
            sb.append(host.replace(".", "\\."))
            sb.append("-ad {\n  display: none !important;\n}\n")
            sb.append("#@#.")
            sb.append(host.replace(".", "\\."))
            sb.append("-popup {\n  display: none !important;\n}\n")
        }

        return sb.toString().toByteArray()
    }
}