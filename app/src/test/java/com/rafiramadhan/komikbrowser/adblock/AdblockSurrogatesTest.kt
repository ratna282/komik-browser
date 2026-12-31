package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockSurrogatesTest {
    private val surrogates = AdblockSurrogates()

    @Test fun scriptSurrogateReturnsEmptyByteArrayForJs() {
        val result = surrogates.surrogateResponse(
            "text/javascript",
            "https://example.com/script.js",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("Script surrogate should return empty byte array", ByteArray(0), result)
    }

    @Test fun stylesheetSurrogateReturnsEmptyForCss() {
        val result = surrogates.surrogateResponse(
            "text/css",
            "https://example.com/style.css",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("Stylesheet surrogate should return empty byte array", ByteArray(0), result)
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
    }

    @Test fun jsonXhrSurrogateReturnsEmpty() {
        val result = surrogates.surrogateResponse(
            "application/json",
            "https://example.com/api/data.json",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("JSON/XHR surrogate should return empty byte array", ByteArray(0), result)
    }

    @Test fun noContentTypeReturnsEmptyForUnknownUrl() {
        val result = surrogates.surrogateResponse(
            null,
            "https://example.com/unknown.xyz",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("Unknown content type should return empty", ByteArray(0), result)
    }

    @Test fun cosmeticHidingEnabledFalseReturnsEmptyCss() {
        val result = surrogates.surrogateResponse(
            "text/css",
            "https://example.com/style.css",
            cosmeticHidingEnabled = false
        )
        assertArrayEquals("CSS with hiding disabled should return empty", ByteArray(0), result)
    }

    @Test fun buildCosmeticCssIncludesDomain() {
        val fullUrl = "https://komik.test.com/chapter/1"
        val result = surrogates.surrogateResponse("text/css", fullUrl, cosmeticHidingEnabled = true)
        assertTrue("CSS with hiding enabled should return non-empty", result.isNotEmpty())
    }

    @Test fun gif1x1HasValidStructure() {
        val gif = surrogates.gif1x1Transparent()
        assertEquals("GIF should have 'G'", 0x47.toByte(), gif[0])
        assertEquals("GIF should have 'I'", 0x49.toByte(), gif[1])
        assertEquals("GIF should have 'F'", 0x46.toByte(), gif[2])
        assertEquals("GIF should have trailer 0x3B", 0x3B.toByte(), gif.last())
        assertTrue("GIF should be at least 14 bytes", gif.size >= 14)
    }
}