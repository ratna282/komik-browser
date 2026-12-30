package com.rafiramadhan.komikbrowser.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SslErrorHandlingTest {
    @Test fun onlySameHostAsPageCountsAsMainFrame() {
        assertTrue(isMainFrameSslError("https://news.test/artikel", "https://news.test/artikel"))
        assertTrue(isMainFrameSslError("https://NEWS.test:443/x", "https://news.test/y"))
        assertFalse(isMainFrameSslError("https://ads.test/banner", "https://news.test/artikel"))
        assertFalse(isMainFrameSslError(null, "https://news.test/"))
        assertFalse(isMainFrameSslError("https://news.test/", null))
        assertFalse(isMainFrameSslError("bukan url", "https://news.test/"))
    }

    @Test fun messageNamesHostAndKeepsIndonesianWording() {
        val message = sslErrorMessage("news.test", 2)
        assertTrue(message.contains("Koneksi tidak aman"))
        assertTrue(message.contains("news.test"))
        assertTrue(sslErrorMessage(null, 0).contains("Koneksi tidak aman"))
    }
}
