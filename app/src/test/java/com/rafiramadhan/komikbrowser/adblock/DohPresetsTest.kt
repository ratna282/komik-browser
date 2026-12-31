package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DohPresetsTest {
    @Test fun offersGoogleCloudflareAndQuad9DirectDns() {
        assertEquals(
            listOf(
                "google" to "https://dns.google/dns-query",
                "cloudflare" to "https://cloudflare-dns.com/dns-query",
                "quad9" to "https://dns.quad9.net/dns-query",
                "adguard" to "https://dns.adguard-dns.com/dns-query",
            ),
            DohPresets.options.map { it.id to it.url },
        )
        assertTrue(DohPresets.options.all { it.label.isNotBlank() })
    }

    @Test fun optionForUrlMatchesPresetAndRejectsOthers() {
        assertEquals("google", DohPresets.optionForUrl("https://dns.google/dns-query")?.id)
        assertEquals("cloudflare", DohPresets.optionForUrl("  https://cloudflare-dns.com/dns-query ")?.id)
        assertEquals("quad9", DohPresets.optionForUrl("https://dns.quad9.net/dns-query")?.id)
        assertEquals("adguard", DohPresets.optionForUrl("https://dns.adguard-dns.com/dns-query")?.id)
        assertTrue(DohPresets.options.all { it.url.startsWith("https://") })
        assertNull(DohPresets.optionForUrl("https://my.ublockdns.com/someprofile"))
        assertNull(DohPresets.optionForUrl(""))
    }
}
