package com.rafiramadhan.komikbrowser.vpn

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object UblockDnsPolicy {
    const val HOME_URL = "https://ublockdns.com"
    const val DASHBOARD_URL = "https://my.ublockdns.com"
    const val FALLBACK_DOH_URL = "https://cloudflare-dns.com/dns-query"

    fun isValidDohUrl(raw: String): Boolean {
        val url = raw.trim().toHttpUrlOrNull() ?: return false
        if (!url.isHttps) return false
        val host = url.host.lowercase()
        return host == "ublockdns.com" || host.endsWith(".ublockdns.com")
    }
}
