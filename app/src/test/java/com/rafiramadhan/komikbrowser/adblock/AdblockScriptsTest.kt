package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockScriptsTest {
    private val scripts = AdblockScripts(cosmeticHidingEnabled = true)

    @Test fun hiddenSelectorsReturnsGlobalWhenEnabled() {
        val result = scripts.hiddenSelectors(pageHost = "komik.test")
        assertTrue("Should include global overlay", result.contains("#@#.komik-browser-ad-overlay"))
        assertTrue("Should include global popup guard", result.contains("#@#.komik-browser-popup-guard"))
    }

    @Test fun hiddenSelectorsReturnsDomainSpecific() {
        val result = scripts.hiddenSelectors(pageHost = "example.com")
        assertTrue("Should include example.com-ad", result.contains("#@#.example.com-ad"))
        assertTrue("Should include example.com-popup", result.contains("#@#.example.com-popup"))
    }

    @Test fun hiddenSelectorsEmptyWhenDisabled() {
        val scriptsDisabled = AdblockScripts(cosmeticHidingEnabled = false)
        val result = scriptsDisabled.hiddenSelectors(pageHost = "komik.test")
        assertTrue("Should be empty when disabled", result.isEmpty())
    }

    @Test fun cosmeticCssStringReturnsContentWhenEnabled() {
        val result = scripts.cosmeticCssString(pageHost = "komik.test")
        assertFalse("Should return non-empty when enabled", result.isEmpty())
        assertTrue("Should contain global overlay rule", result.contains("display: none !important"))
    }

    @Test fun cosmeticCssStringEmptyWhenDisabled() {
        val scriptsDisabled = AdblockScripts(cosmeticHidingEnabled = false)
        val result = scriptsDisabled.cosmeticCssString(pageHost = "komik.test")
        assertTrue("Should be empty when disabled", result.isEmpty())
    }

    @Test fun isPotentialPopupWithoutUserGesture() {
        assertTrue("HTTP URL without gesture should be potential popup", scripts.isPotentialPopup("https://example.com/popup", hasUserGesture = false))
        assertFalse("HTTPS URL with gesture should NOT be potential popup", scripts.isPotentialPopup("https://example.com/ok", hasUserGesture = true))
        assertTrue("HTTPS URL without gesture IS potential popup", scripts.isPotentialPopup("https://example.com/ok", hasUserGesture = false))
    }

    @Test fun isSuspiciousRedirectCrossDomain() {
        assertTrue("Cross-domain redirect without gesture should be suspicious",
            scripts.isSuspiciousRedirect(
                "https://example.com/orig",
                "https://ads.tracking.com/go",
                "example.com",
                "ads.tracking.com",
                hasUserGesture = false
            ))
    }

    @Test fun isSuspiciousRedirectSameDomain() {
        assertFalse("Same-domain redirect should NOT be suspicious",
            scripts.isSuspiciousRedirect(
                "https://example.com/orig",
                "https://example.com/new",
                "example.com",
                "example.com",
                hasUserGesture = false
            ))
    }

    @Test fun isSuspiciousRedirectWithGesture() {
        assertFalse("Redirect with user gesture should NOT be suspicious",
            scripts.isSuspiciousRedirect(
                "https://example.com/orig",
                "https://ads.tracking.com/go",
                "example.com",
                "ads.tracking.com",
                hasUserGesture = true
            ))
    }

    @Test fun suspicousRedirectSnackbar() {
        assertEquals("Snackbar text should be 'Izinkan sekali'", "Izinkan sekali", scripts.suspicousRedirectSnackbar())
    }

    @Test fun suspicousRedirectSameDomainBypass() {
        assertFalse("Same domain should bypass suspicious redirect check",
            scripts.isSuspiciousRedirect(
                "https://example.com/orig",
                "https://example.com/sub/page",
                "example.com",
                "example.com",
                hasUserGesture = false
            ))
    }

    @Test fun cosmeticCssNeverTargetsDocumentRootsOrCaptchaModals() {
        val css = scripts.cosmeticCssString("komik.test")
        assertFalse(css.contains("html {"))
        assertFalse(css.contains("body {"))
        assertFalse(css.contains("#app"))
        assertFalse(css.contains("#root"))
        assertFalse(css.contains("captcha", ignoreCase = true) && css.contains("display: none"))
    }

    @Test fun cosmeticInjectionScriptIsAnIifeUsingTextContentAndSafeQuoting() {
        val css = ".iklan { display: none !important; }\n</style><script>alert(1)</script>"
        val script = scripts.cosmeticInjectionScript(css)
        assertTrue(script.startsWith("(function(){"))
        assertTrue(script.endsWith("})();"))
        assertTrue(script.contains("textContent"))
        assertTrue(script.contains("\\\"") || script.contains("\\u003c") || !script.contains("</script>"))
        assertFalse(script.contains("javascript:"))
        assertEquals("", scripts.cosmeticInjectionScript(""))
    }

    @Test fun engineCosmeticSelectorsAreFilteredBeforeInjection() {
        val dangerous = listOf("html", "body", "#app", "#root", ".captcha-modal", ".login-modal", ".gc-bubbleDefault")
        val safe = listOf(".ad-banner", "#ads-top", "div.promo")
        val filtered = AdblockScripts.sanitizeSelectors(dangerous + safe)
        assertEquals(safe, filtered)
    }
}