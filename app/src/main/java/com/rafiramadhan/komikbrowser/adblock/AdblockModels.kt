package com.rafiramadhan.komikbrowser.adblock

enum class TrackerBlockingMode { NORMAL, AGGRESSIVE, INACTIVE }

data class AdblockConfig(
    val dohUrl: String = "",
    val enabled: Boolean = false,
    val adblockEnabled: Boolean = true,
    val strictMode: Boolean = false,
    val trackerBlockingMode: TrackerBlockingMode = TrackerBlockingMode.NORMAL,
    val filterUrls: List<String> = emptyList(),
    val customBlockRules: String = "",
    val customAllowRules: String = "",
    val autoUpdateFilters: Boolean = false,
    val cosmeticHidingEnabled: Boolean = false,
    val internalDnsEnabled: Boolean = false,
    val popupGuardEnabled: Boolean = true,
    val blockFirstLoad3p: Boolean = false,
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
