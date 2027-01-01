package com.rafiramadhan.komikbrowser.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextRescanPolicyTest {
    @Test
    fun `settle waits until signature stable for quiet period`() {
        val tracker = DomSettleTracker()
        val sig = DomSignature(candidates = 5, textLen = 100, ready = true, href = "https://x/a")
        assertEquals(SettleDecision.WAIT, tracker.offer(sig, 0))
        assertEquals(SettleDecision.WAIT, tracker.offer(sig, 500))
        assertEquals(SettleDecision.SCAN, tracker.offer(sig, 800))
    }

    @Test
    fun `settle scans on changed signature restarting quiet clock`() {
        val tracker = DomSettleTracker()
        assertEquals(SettleDecision.WAIT, tracker.offer(DomSignature(5, 100, true), 0))
        assertEquals(SettleDecision.WAIT, tracker.offer(DomSignature(5, 120, true), 600))
        assertEquals(SettleDecision.WAIT, tracker.offer(DomSignature(5, 120, true), 900))
        assertEquals(SettleDecision.SCAN, tracker.offer(DomSignature(5, 120, true), 1300))
    }

    @Test
    fun `settle scans at timeout even when page never stable`() {
        val tracker = DomSettleTracker()
        var decision = SettleDecision.WAIT
        var now = 0L
        var len = 100
        while (now <= 3000) {
            decision = tracker.offer(DomSignature(5, len++, true), now)
            if (decision == SettleDecision.SCAN) break
            now += 100
        }
        assertEquals(SettleDecision.SCAN, decision)
    }

    @Test
    fun `ticker text detected but normal chapter sentence not`() {
        listOf("12:30", "5 menit lalu", "1,2 rb", "3K", "12/01/2027", "12.30 PM").forEach {
            assertTrue("expected ticker: $it", TextRescanPolicy.isTickerText(it))
        }
        assertFalse(TextRescanPolicy.isTickerText("Bab 12: pertarungan dimulai"))
        assertFalse(TextRescanPolicy.isTickerText("Tunggu aku di gerbang kota."))
    }

    @Test
    fun `content swap requires at least four applied and half missing`() {
        assertFalse(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 2, appliedTotal = 4))
        assertTrue(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 4, appliedTotal = 8))
        assertFalse(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 3, appliedTotal = 8))
        assertTrue(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 5, appliedTotal = 10))
    }

    @Test
    fun `route url ignores fragment but keeps query`() {
        assertEquals("https://x/a?p=2", TextRescanPolicy.normalizeRouteUrl("https://x/a?p=2#c1"))
        assertEquals("https://x/a?p=2", TextRescanPolicy.normalizeRouteUrl("https://x/a?p=2#c2"))
        assertEquals("https://x/a", TextRescanPolicy.normalizeRouteUrl("https://x/a#/chapter/2"))
    }

    @Test
    fun `auto rescan only for text modes when auto on and not restored paused or plain`() {
        assertTrue(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = true,
                mode = PageTranslationMode.TEXT,
                restoredForCurrentLoad = false,
                tabPaused = false,
                isPlainText = false,
            ),
        )
        assertTrue(
            TextRescanPolicy.shouldRunAutoRescan(true, PageTranslationMode.ALL, false, false, false),
        )
        assertFalse(TextRescanPolicy.shouldRunAutoRescan(false, PageTranslationMode.TEXT, false, false, false))
        assertFalse(TextRescanPolicy.shouldRunAutoRescan(true, PageTranslationMode.IMAGE, false, false, false))
        assertFalse(TextRescanPolicy.shouldRunAutoRescan(true, PageTranslationMode.TEXT, true, false, false))
        assertFalse(TextRescanPolicy.shouldRunAutoRescan(true, PageTranslationMode.TEXT, false, true, false))
        assertFalse(TextRescanPolicy.shouldRunAutoRescan(true, PageTranslationMode.TEXT, false, false, true))
    }

    @Test
    fun `post load delays and thresholds match spec`() {
        assertEquals(listOf(1500L, 3500L), TextRescanPolicy.POST_LOAD_DELAYS_MS.toList())
        assertEquals(700L, TextRescanPolicy.SETTLE_QUIET_MS)
        assertEquals(3000L, TextRescanPolicy.SETTLE_TIMEOUT_MS)
        assertEquals(800L, TextRescanPolicy.PROBE_INTERVAL_MS)
        assertEquals(2, TextRescanPolicy.AUTO_RETRY_LIMIT)
    }
}
