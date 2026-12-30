package com.rafiramadhan.komikbrowser.adblock

enum class TrackerBlockingMode { NORMAL, AGGRESSIVE, INACTIVE }

data class AdblockConfig(
    val dohUrl: String = "",
    val enabled: Boolean = false,
    val strictMode: Boolean = false,
    val trackerBlockingMode: TrackerBlockingMode = TrackerBlockingMode.NORMAL,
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
