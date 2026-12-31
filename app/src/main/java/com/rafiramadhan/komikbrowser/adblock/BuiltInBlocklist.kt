package com.rafiramadhan.komikbrowser.adblock

/**
 * Built-in ad/tracker host list with two tiers. NORMAL blocks core ad-serving
 * hosts; AGGRESSIVE additionally blocks analytics/trackers and hosts whose
 * labels look like ad/tracking endpoints. Domains match by host suffix.
 * This is a curated subset of widely recognized endpoints, not a
 * user-editable filter list.
 */
object BuiltInBlocklist {
    val normalHosts: Set<String> = setOf(
        "2mdn.net",
        "adform.net",
        "ads.yahoo.com",
        "adsafeprotected.com",
        "adsrvr.org",
        "adservice.google.com",
        "amazon-adsystem.com",
        "casalemedia.com",
        "contextweb.com",
        "criteo.com",
        "criteo.net",
        "doubleclick.net",
        "emxdgt.com",
        "googlesyndication.com",
        "googleadservices.com",
        "indexexchange.com",
        "invitemedia.com",
        "lijit.com",
        "media.net",
        "openx.net",
        "outbrain.com",
        "adsterra.com",
        "adcash.com",
        "clickadu.com",
        "exoclick.com",
        "highperformanceformat.com",
        "hilltopads.net",
        "juicyads.com",
        "onclickads.net",
        "popads.net",
        "popcash.net",
        "profitableratecpm.com",
        "propellerads.com",
        "trafficjunky.net",
        "pubmatic.com",
        "rubiconproject.com",
        "smartadserver.com",
        "sovrn.com",
        "taboola.com",
        "yieldmo.com",
    )

    val aggressiveHosts: Set<String> = setOf(
        "adsymptotic.com",
        "adition.com",
        "analytics.tiktok.com",
        "api.amplitude.com",
        "api.mixpanel.com",
        "api.segment.io",
        "bat.bing.com",
        "bidswitch.net",
        "cdn.heapanalytics.com",
        "cdn.segment.com",
        "chartbeat.com",
        "connect.facebook.net",
        "ct.pinterest.com",
        "demdex.net",
        "edge.fullstory.com",
        "everesttech.net",
        "fwmrm.net",
        "google-analytics.com",
        "googletagmanager.com",
        "quantcount.com",
        "quantserve.com",
        "scorecardresearch.com",
        "script.hotjar.com",
        "sharethrough.com",
        "springserve.com",
        "static.hotjar.com",
        "unrulymedia.com",
    )

    private val aggressiveLabels: Set<String> = setOf(
        "ads",
        "adservice",
        "adserving",
        "analytics",
        "tracking",
    )

    /**
     * @param pageHost domain halaman yang memuat request. Heuristik label
     * (ads/analytics/tracking) hanya berlaku untuk request pihak ketiga;
     * tanpa [pageHost] heuristik tidak diterapkan.
     */
    fun isBlockedHost(host: String, mode: TrackerBlockingMode, pageHost: String? = null): Boolean {
        if (mode == TrackerBlockingMode.INACTIVE) return false
        val normalized = host.trim().lowercase().trimEnd('.')
        if (normalized.isEmpty()) return false
        if (matchesAny(normalized, normalHosts)) return true
        if (mode == TrackerBlockingMode.AGGRESSIVE) {
            if (matchesAny(normalized, aggressiveHosts)) return true
            val thirdParty = pageHost != null &&
                pageHost.isNotBlank() &&
                FilterRuleEngine.isThirdParty(normalized, pageHost.trim().lowercase().trimEnd('.'))
            if (thirdParty && normalized.split('.').any { it in aggressiveLabels }) return true
        }
        return false
    }

    private fun matchesAny(host: String, entries: Set<String>): Boolean =
        entries.any { entry -> host == entry || host.endsWith(".$entry") }
}
