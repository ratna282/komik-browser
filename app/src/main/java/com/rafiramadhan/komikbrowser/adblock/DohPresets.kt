package com.rafiramadhan.komikbrowser.adblock

object DohPresets {
    data class Option(val id: String, val label: String, val url: String)

    val options: List<Option> = listOf(
        Option(id = "google", label = "Google", url = "https://dns.google/dns-query"),
        Option(id = "cloudflare", label = "Cloudflare", url = "https://cloudflare-dns.com/dns-query"),
        Option(id = "quad9", label = "Quad9", url = "https://dns.quad9.net/dns-query"),
        Option(id = "adguard", label = "AdGuard (blokir iklan)", url = "https://dns.adguard-dns.com/dns-query"),
    )

    fun optionForUrl(raw: String): Option? {
        val url = raw.trim()
        return options.firstOrNull { it.url == url }
    }
}
