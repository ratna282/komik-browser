package com.rafiramadhan.komikbrowser.translator

data class DomSignature(
    val candidates: Int,
    val textLen: Int,
    val ready: Boolean,
    val href: String = "",
    val token: String? = null,
)

enum class SettleDecision { WAIT, SCAN }

/** Menunggu DOM tenang (jumlah kandidat & panjang teks tidak berubah) sebelum scan. */
class DomSettleTracker(
    private val quietMs: Long = TextRescanPolicy.SETTLE_QUIET_MS,
    private val timeoutMs: Long = TextRescanPolicy.SETTLE_TIMEOUT_MS,
) {
    private var firstSeenMs: Long? = null
    private var lastChangeMs = 0L
    private var lastCandidates = -1
    private var lastTextLen = -1

    fun reset() {
        firstSeenMs = null
        lastChangeMs = 0L
        lastCandidates = -1
        lastTextLen = -1
    }

    fun offer(signature: DomSignature, nowMs: Long): SettleDecision {
        val first = firstSeenMs
        if (first == null) {
            firstSeenMs = nowMs
            lastChangeMs = nowMs
            lastCandidates = signature.candidates
            lastTextLen = signature.textLen
        } else if (signature.candidates != lastCandidates || signature.textLen != lastTextLen) {
            lastChangeMs = nowMs
            lastCandidates = signature.candidates
            lastTextLen = signature.textLen
        }
        val started = firstSeenMs ?: nowMs
        if (nowMs - started >= timeoutMs) return SettleDecision.SCAN
        if (signature.ready && nowMs - lastChangeMs >= quietMs) return SettleDecision.SCAN
        return SettleDecision.WAIT
    }
}

object TextRescanPolicy {
    const val SETTLE_QUIET_MS = 700L
    const val SETTLE_TIMEOUT_MS = 3000L
    const val SETTLE_POLL_MS = 150L
    const val PROBE_INTERVAL_MS = 800L
    const val OBSERVER_THROTTLE_MS = 800L
    const val SCROLL_THROTTLE_MS = 1000L
    val POST_LOAD_DELAYS_MS = longArrayOf(1500L, 3500L)
    const val AUTO_RETRY_LIMIT = 2

    const val CHROME_SELECTOR =
        "footer,nav,[role=\"navigation\"],[role=\"contentinfo\"],[class*=\"comment\"],[id*=\"comment\"]," +
            "[class*=\"komentar\"],[class*=\"recommend\"],[id*=\"recommend\"],[class*=\"related\"]," +
            "[class*=\"sidebar\"],[class*=\"widget\"],[class*=\"ads\"],[class*=\"advert\"]"

    private val CLOCK = Regex("^\\d{1,2}[:.]\\d{2}(\\s?[ap]m)?$", RegexOption.IGNORE_CASE)
    private val DATE = Regex("^\\d{1,2}[/\\-.]\\d{1,2}[/\\-.]\\d{2,4}$|^\\d{4}-\\d{2}-\\d{2}$")
    private val RELATIVE_TIME = Regex(
        "^\\d+\\s*(detik|menit|jam|hari|minggu|bulan|tahun|sec|min|hour|day|week|month|year)s?\\s+(lalu|yang lalu|ago)$",
        RegexOption.IGNORE_CASE,
    )
    private val COUNTER = Regex(
        "^\\d+([.,]\\d+)?\\s*(rb|ribu|jt|juta|k|m|rbx|views?|tayangan|dibaca|komentar)?$",
        RegexOption.IGNORE_CASE,
    )

    fun normalizeText(text: String): String = text.trim().replace(Regex("\\s+"), " ").lowercase()

    fun isTickerText(text: String): Boolean {
        val normalized = normalizeText(text)
        if (normalized.isEmpty()) return false
        return CLOCK.matches(normalized) ||
            DATE.matches(normalized) ||
            RELATIVE_TIME.matches(normalized) ||
            COUNTER.matches(normalized)
    }

    fun shouldTreatAsContentSwap(appliedMissing: Int, appliedTotal: Int): Boolean =
        appliedTotal >= 4 && appliedMissing >= 4 && appliedMissing * 2 >= appliedTotal

    fun normalizeRouteUrl(url: String?): String =
        url.orEmpty().trim().substringBefore('#')

    fun shouldRunAutoRescan(
        autoTranslate: Boolean,
        mode: PageTranslationMode,
        restoredForCurrentLoad: Boolean,
        tabPaused: Boolean,
        isPlainText: Boolean,
    ): Boolean {
        if (!autoTranslate || restoredForCurrentLoad || tabPaused || isPlainText) return false
        return mode == PageTranslationMode.TEXT || mode == PageTranslationMode.ALL
    }
}
