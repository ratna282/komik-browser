package com.rafiramadhan.komikbrowser.adblock

data class AdblockConfig(
    val dohUrl: String = "",
    val enabled: Boolean = false,
    val strictMode: Boolean = false,
)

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
