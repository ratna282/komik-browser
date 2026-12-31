package com.rafiramadhan.komikbrowser.adblock

enum class ActivityDecision { BLOCKED, ALLOWED, BYPASS }

enum class ActivitySource { BUILT_IN, FILTER_LIST, CUSTOM, DNS, POPUP, WHITELIST }

data class ActivityEntry(
    val timestampMs: Long,
    val pageHost: String,
    val requestHost: String,
    val decision: ActivityDecision,
    val source: ActivitySource,
)

enum class ActivityFilter { ALL, BLOCKED, ALLOWED }

/** Ring buffer log aktivitas blokir (maksimal 200 entri terbaru). */
class AdblockActivityLog(
    private val maxEntries: Int = MAX_ENTRIES,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val entries = ArrayDeque<ActivityEntry>()

    @Synchronized
    fun record(
        pageHost: String?,
        requestHost: String,
        decision: ActivityDecision,
        source: ActivitySource,
    ) {
        val entry = ActivityEntry(
            timestampMs = clockMs(),
            pageHost = pageHost.orEmpty().lowercase(),
            requestHost = requestHost.lowercase(),
            decision = decision,
            source = source,
        )
        entries.addFirst(entry)
        while (entries.size > maxEntries) entries.removeLast()
    }

    @Synchronized
    fun all(): List<ActivityEntry> = entries.toList()

    @Synchronized
    fun filtered(filter: ActivityFilter): List<ActivityEntry> = when (filter) {
        ActivityFilter.ALL -> entries.toList()
        ActivityFilter.BLOCKED -> entries.filter { it.decision == ActivityDecision.BLOCKED }
        ActivityFilter.ALLOWED -> entries.filter { it.decision == ActivityDecision.ALLOWED }
    }

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        const val MAX_ENTRIES = 200
    }
}
