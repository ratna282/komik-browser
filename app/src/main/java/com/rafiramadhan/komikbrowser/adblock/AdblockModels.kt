package com.rafiramadhan.komikbrowser.adblock

data class AdblockConfig(
    val dohUrl: String = "",
    val enabled: Boolean = false,
    val strictMode: Boolean = false,
    val filterText: String = DEFAULT_FILTERS,
    val filterUrls: List<String> = emptyList(),
) {
    companion object {
        const val DEFAULT_FILTERS = """! Daftar filter bawaan
||doubleclick.net^
||googlesyndication.com^
||googleadservices.com^
||adservice.google.com^
"""
    }
}

data class AdblockDnsState(
    val config: AdblockConfig = AdblockConfig(),
    val whitelist: List<String> = emptyList(),
    val blockedCount: Int = 0,
    val isTesting: Boolean = false,
    val testMessage: String? = null,
    val testOk: Boolean = false,
    val dnsHealthy: Boolean = true,
)

class AdblockException(message: String) : Exception(message)
