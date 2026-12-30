package com.rafiramadhan.komikbrowser.browser

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserLinksTest {
    @Test fun recognizesExternalSchemesOnly() {
        assertTrue(BrowserLinks.isExternalScheme("mailto:a@b.test"))
        assertTrue(BrowserLinks.isExternalScheme("tel:+62812"))
        assertTrue(BrowserLinks.isExternalScheme("market://details?id=x"))
        assertTrue(BrowserLinks.isExternalScheme("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(BrowserLinks.isExternalScheme("https://a.test"))
        assertFalse(BrowserLinks.isExternalScheme("javascript:alert(1)"))
        assertFalse(BrowserLinks.isExternalScheme("file:///etc/passwd"))
    }

    @Test fun convertsIntentUrlWithSchemeAndFallback() {
        assertEquals(
            "https://open.test/scan?code=123",
            BrowserLinks.toExternalUri("intent://open.test/scan#Intent;scheme=https;S.code=123;S.browser_fallback_url=https://fallback.test;end"),
        )
        assertEquals(
            "https://fallback.test/page",
            BrowserLinks.toExternalUri("intent://x#Intent;S.browser_fallback_url=https://fallback.test/page;end"),
        )
        assertNotNull(BrowserLinks.buildExternalIntent("mailto:a@b.test"))
        assertNull(BrowserLinks.buildExternalIntent("javascript:alert(1)"))
    }

    @Test fun shareIntentCarriesUrlSubjectAndPlainTextType() {
        val intent = BrowserLinks.shareIntent("https://a.test/x", "Judul")
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        assertEquals("https://a.test/x", intent.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("Judul", intent.getStringExtra(Intent.EXTRA_SUBJECT))
    }
}
