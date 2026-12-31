package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockSurrogatesTest {
    private val surrogates = AdblockSurrogates()

    @Test fun scriptSurrogateReturnsValidNoopCommentForJs() {
        val result = surrogates.surrogateResponse(
            "text/javascript",
            "https://example.com/script.js",
            cosmeticHidingEnabled = false
        )
        assertEquals("/* blocked */", result.toString(Charsets.UTF_8))
        assertEquals("application/javascript", surrogates.surrogateMimeType("text/javascript", "https://example.com/script.js"))
        assertEquals("application/javascript", surrogates.surrogateMimeType(null, "https://example.com/app.js"))
    }

    @Test fun stylesheetSurrogateReturnsEmptyForCss() {
        val result = surrogates.surrogateResponse(
            "text/css",
            "https://example.com/style.css",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("Stylesheet surrogate should return empty byte array", ByteArray(0), result)
        assertEquals("text/css", surrogates.surrogateMimeType("text/css", "https://example.com/style.css"))
    }

    @Test fun pixelTrackerReturnsGif1x1() {
        val result = surrogates.surrogateResponse(
            "image/gif",
            "https://example.com/tracker.gif",
            cosmeticHidingEnabled = false
        )
        assertFalse("Pixel tracker surrogate should return non-empty GIF", result.isEmpty())
        assertEquals("GIF should start with G", 0x47.toByte(), result[0])
        assertEquals("GIF should start with I", 0x49.toByte(), result[1])
        assertEquals("GIF should start with F", 0x46.toByte(), result[2])
        assertEquals("image/gif", surrogates.surrogateMimeType("image/gif", "https://example.com/tracker.gif"))
    }

    @Test fun jsonXhrSurrogateReturnsEmptyObjectJson() {
        val result = surrogates.surrogateResponse(
            "application/json",
            "https://example.com/api/data.json",
            cosmeticHidingEnabled = false
        )
        assertEquals("{}", result.toString(Charsets.UTF_8))
        assertEquals("application/json", surrogates.surrogateMimeType("application/json", "https://example.com/api/data.json"))
        assertEquals("application/json", surrogates.surrogateMimeType(null, "https://example.com/api/data.json"))
    }

    @Test fun noContentTypeReturnsEmptyForUnknownUrl() {
        val result = surrogates.surrogateResponse(
            null,
            "https://example.com/unknown.xyz",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("Unknown content type should return empty", ByteArray(0), result)
        assertEquals("text/plain", surrogates.surrogateMimeType(null, "https://example.com/unknown.xyz"))
    }

    @Test fun cosmeticHidingEnabledFalseReturnsEmptyCss() {
        val result = surrogates.surrogateResponse(
            "text/css",
            "https://example.com/style.css",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("CSS with hiding disabled should return empty", ByteArray(0), result)
    }

    @Test fun buildCosmeticCssIncludesDomainAndIsValidCss() {
        val fullUrl = "https://komik.test.com/chapter/1"
        val result = surrogates.surrogateResponse("text/css", fullUrl, cosmeticHidingEnabled = true)
        val css = result.toString(Charsets.UTF_8)
        assertTrue("CSS with hiding enabled should return non-empty", css.isNotBlank())
        assertFalse("Cosmetic CSS must not contain ABP #@# syntax", css.contains("#@#"))
        assertTrue(css.contains(".komik\\.test\\.com-ad"))
        assertFalse(css.contains("html {"))
        assertFalse(css.contains("body {"))
    }

    @Test fun gif1x1HasValidStructure() {
        val gif = surrogates.gif1x1Transparent()
        assertEquals("GIF should have 'G'", 0x47.toByte(), gif[0])
        assertEquals("GIF should have 'I'", 0x49.toByte(), gif[1])
        assertEquals("GIF should have 'F'", 0x46.toByte(), gif[2])
        assertEquals("GIF should have trailer 0x3B", 0x3B.toByte(), gif.last())
        assertTrue("GIF should be at least 14 bytes", gif.size >= 14)
    }

    @Test fun mainFrameBlockPageIsHtml403WithClearActionsAndReason() {
        val html = surrogates.blockPageHtml(
            host = "iklan.example",
            originalUrl = "https://iklan.example/beranda",
            source = "CUSTOM",
        )
        assertTrue(html.contains("Situs diblokir"))
        assertTrue(html.contains("iklan.example"))
        assertTrue(html.contains("CUSTOM"))
        assertTrue(html.contains("Izinkan situs ini &amp; muat ulang") || html.contains("Izinkan situs ini & muat ulang"))
        assertTrue(html.contains("Kembali"))
        assertTrue(html.contains("<html"))
        assertTrue(html.contains("charset=\"utf-8\"") || html.contains("charset=utf-8"))

        val payload = surrogates.blockPagePayload("iklan.example", "https://iklan.example/x", "FILTER_LIST")
        assertEquals("text/html", payload.mimeType)
        assertEquals("utf-8", payload.encoding)
        assertEquals(403, payload.statusCode)
        assertTrue(payload.body.toString(Charsets.UTF_8).contains("Situs diblokir"))
        assertFalse(payload.statusCode == 200)
        assertFalse(payload.statusCode == 204)
    }
}
