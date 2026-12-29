package com.rafiramadhan.komikbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewPolicyTest {
    @Test fun allowsHttpAndHttpsOnly() {
        assertTrue(WebViewPolicy.isAllowedNavigation("https://a.test"))
        assertTrue(WebViewPolicy.isAllowedNavigation("http://a.test"))
        assertTrue(WebViewPolicy.isAllowedNavigation("HTTPS://A.TEST/path"))
        assertFalse(WebViewPolicy.isAllowedNavigation("javascript:alert(1)"))
        assertFalse(WebViewPolicy.isAllowedNavigation("file:///etc/passwd"))
        assertFalse(WebViewPolicy.isAllowedNavigation("intent://x"))
        assertFalse(WebViewPolicy.isAllowedNavigation("about:blank"))
        assertFalse(WebViewPolicy.isAllowedNavigation("data:text/html,<h1>x</h1>"))
    }

    @Test fun historyLabelUsesHostWhenTitleMissing() {
        assertEquals("a.test", WebViewPolicy.historyLabel("https://a.test/x", null))
        assertEquals("a.test", WebViewPolicy.historyLabel("https://a.test/x", "   "))
    }

    @Test fun historyLabelTrimsTitleWhenPresent() {
        assertEquals("Judul", WebViewPolicy.historyLabel("https://a.test/x", "  Judul  "))
    }

    @Test fun historyLabelHandlesMalformedUrl() {
        assertEquals("bukan url", WebViewPolicy.historyLabel("bukan url", null))
    }
}
