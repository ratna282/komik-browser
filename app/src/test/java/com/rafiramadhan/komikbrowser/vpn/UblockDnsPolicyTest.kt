package com.rafiramadhan.komikbrowser.vpn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UblockDnsPolicyTest {
    @Test fun acceptsHttpsUrlsOnUblockDnsHosts() {
        assertTrue(UblockDnsPolicy.isValidDohUrl("https://abc.doh.ublockdns.com/dns-query?k=1"))
        assertTrue(UblockDnsPolicy.isValidDohUrl("https://my.ublockdns.com/dns-query"))
        assertTrue(UblockDnsPolicy.isValidDohUrl("https://ublockdns.com"))
        assertTrue(UblockDnsPolicy.isValidDohUrl("https://sub.ublockdns.com/apa-saja?x=1#frag"))
    }

    @Test fun acceptsDirectDnsPresetUrls() {
        assertTrue(UblockDnsPolicy.isValidDohUrl("https://dns.google/dns-query"))
        assertTrue(UblockDnsPolicy.isValidDohUrl("https://cloudflare-dns.com/dns-query"))
        assertTrue(UblockDnsPolicy.isValidDohUrl("https://dns.quad9.net/dns-query"))
        assertFalse(UblockDnsPolicy.isValidDohUrl("http://dns.google/dns-query"))
        assertFalse(UblockDnsPolicy.isValidDohUrl("https://dns.google.evil.com/dns-query"))
    }

    @Test fun rejectsNonHttpsForeignHostsAndMalformedUrls() {
        assertFalse(UblockDnsPolicy.isValidDohUrl("http://abc.ublockdns.com/dns-query"))
        assertFalse(UblockDnsPolicy.isValidDohUrl("https://evil.com/dns-query"))
        assertFalse(UblockDnsPolicy.isValidDohUrl("https://notublockdns.com/x"))
        assertFalse(UblockDnsPolicy.isValidDohUrl("https://ublockdns.com.evil.com/x"))
        assertFalse(UblockDnsPolicy.isValidDohUrl(""))
        assertFalse(UblockDnsPolicy.isValidDohUrl("bukan url"))
    }

    @Test fun exposesRequiredConstants() {
        assertTrue(UblockDnsPolicy.HOME_URL == "https://ublockdns.com")
        assertTrue(UblockDnsPolicy.DASHBOARD_URL == "https://my.ublockdns.com")
        assertTrue(UblockDnsPolicy.FALLBACK_DOH_URL == "https://cloudflare-dns.com/dns-query")
    }
}
