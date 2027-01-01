package com.rafiramadhan.komikbrowser.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoTranslatePipelineTest {
    @Test fun routeUrlComparisonIgnoresFragment() {
        assertEquals("https://s.test/ch1", TextRescanPolicy.normalizeRouteUrl("https://s.test/ch1#komentar"))
        assertEquals("https://s.test/ch1", TextRescanPolicy.normalizeRouteUrl(" https://s.test/ch1#/chapter/2 "))
        assertEquals(
            TextRescanPolicy.normalizeRouteUrl("https://s.test/ch1#a"),
            TextRescanPolicy.normalizeRouteUrl("https://s.test/ch1#b"),
        )
        assertEquals("", TextRescanPolicy.normalizeRouteUrl(null))
        // Hash route tidak memicu beginLoad lewat URL; perubahan isinya ditangkap swap konten/observer.
        assertEquals(
            TextRescanPolicy.normalizeRouteUrl("https://s.test/ch1#/chapter/2"),
            TextRescanPolicy.normalizeRouteUrl("https://s.test/ch1#/chapter/3"),
        )
    }

    @Test fun shouldRunAutoRescanMatrix() {
        assertTrue(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = true, mode = PageTranslationMode.TEXT,
                restoredForCurrentLoad = false, tabPaused = false, isPlainText = false,
            ),
        )
        assertTrue(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = true, mode = PageTranslationMode.ALL,
                restoredForCurrentLoad = false, tabPaused = false, isPlainText = false,
            ),
        )
        assertFalse(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = true, mode = PageTranslationMode.IMAGE,
                restoredForCurrentLoad = false, tabPaused = false, isPlainText = false,
            ),
        )
        assertFalse(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = false, mode = PageTranslationMode.TEXT,
                restoredForCurrentLoad = false, tabPaused = false, isPlainText = false,
            ),
        )
        assertFalse(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = true, mode = PageTranslationMode.TEXT,
                restoredForCurrentLoad = true, tabPaused = false, isPlainText = false,
            ),
        )
        assertFalse(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = true, mode = PageTranslationMode.TEXT,
                restoredForCurrentLoad = false, tabPaused = true, isPlainText = false,
            ),
        )
        assertFalse(
            TextRescanPolicy.shouldRunAutoRescan(
                autoTranslate = true, mode = PageTranslationMode.TEXT,
                restoredForCurrentLoad = false, tabPaused = false, isPlainText = true,
            ),
        )
    }

    @Test fun postLoadDelaysAndProbeIntervalsMatchDesign() {
        assertEquals(listOf(1500L, 3500L), TextRescanPolicy.POST_LOAD_DELAYS_MS.toList())
        assertEquals(800L, TextRescanPolicy.PROBE_INTERVAL_MS)
        assertEquals(150L, TextRescanPolicy.SETTLE_POLL_MS)
        assertEquals(700L, TextRescanPolicy.SETTLE_QUIET_MS)
        assertEquals(3000L, TextRescanPolicy.SETTLE_TIMEOUT_MS)
        assertEquals(800L, TextRescanPolicy.OBSERVER_THROTTLE_MS)
        assertEquals(1000L, TextRescanPolicy.SCROLL_THROTTLE_MS)
    }

    @Test fun contentSwapNeedsHalfOfAppliedIdsMissing() {
        assertFalse(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 3, appliedTotal = 8))
        assertFalse(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 3, appliedTotal = 3))
        assertFalse(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 0, appliedTotal = 10))
        assertTrue(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 5, appliedTotal = 8))
        assertTrue(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 4, appliedTotal = 4))
        assertTrue(TextRescanPolicy.shouldTreatAsContentSwap(appliedMissing = 4, appliedTotal = 8))
    }

    @Test fun autoRescanChromeSelectorCoversScopeExclusions() {
        val selector = TextRescanPolicy.CHROME_SELECTOR
        listOf(
            "footer", "nav", "[role=\"navigation\"]", "[role=\"contentinfo\"]",
            "[class*=\"comment\"]", "[id*=\"comment\"]", "[class*=\"komentar\"]",
            "[class*=\"recommend\"]", "[id*=\"recommend\"]", "[class*=\"related\"]",
            "[class*=\"sidebar\"]", "[class*=\"widget\"]", "[class*=\"ads\"]", "[class*=\"advert\"]",
        ).forEach { assertTrue(selector.contains(it)) }
        val manual = PageScripts.scanTextScript(autoScope = false, manual = true)
        val auto = PageScripts.scanTextScript(autoScope = true, manual = false)
        assertTrue(manual.contains("var autoScope = false;"))
        assertTrue(manual.contains("var manual = true;"))
        assertTrue(auto.contains("var autoScope = true;"))
        assertTrue(auto.contains("var manual = false;"))
    }

    @Test fun tickerTextIsRejectedInEveryScanMode() {
        listOf("12:30", "12.30 PM", "01/02/2027", "2027-01-02", "5 menit lalu", "3 jam yang lalu", "1,2 rb", "10K", "3 views").forEach {
            assertTrue("ticker should be rejected: $it", TextRescanPolicy.isTickerText(it))
        }
        listOf("Chapter 12", "Baca selengkapnya", "Halo dunia").forEach {
            assertFalse("normal text should pass: $it", TextRescanPolicy.isTickerText(it))
        }
    }

    @Test fun probeParsesTokenAndDirtyFlag() {
        val probe = PageScripts.parseTextRescanProbe(
            "{\"dirty\":true,\"href\":\"https://s.test/ch2\",\"token\":\"t2\"}",
        )
        assertTrue(probe.valid)
        assertTrue(probe.dirty)
        assertEquals("https://s.test/ch2", probe.href)
        assertEquals("t2", probe.token)

        val tokenless = PageScripts.parseTextRescanProbe("{\"dirty\":false,\"href\":\"\",\"token\":null}")
        assertTrue(tokenless.valid)
        assertFalse(tokenless.dirty)
        assertNull(tokenless.token)

        val broken = PageScripts.parseTextRescanProbe("not-json")
        assertFalse(broken.valid)
    }

    @Test fun scanResultCarriesTokenAndAppliedTotalForSwapDetection() {
        val result = PageScripts.parseTextScan(
            "{\"newBlocks\":[{\"id\":3,\"text\":\"Baru\"}],\"more\":true,\"href\":\"https://s.test/ch1#a\",\"token\":\"tok\",\"stats\":{\"scanned\":9,\"replaced\":3,\"appliedTotal\":8,\"skipped\":{\"hidden\":2}}}",
        )
        assertEquals(1, result!!.newBlocks.size)
        assertEquals(3, result.newBlocks[0].id)
        assertEquals("Baru", result.newBlocks[0].text)
        assertTrue(result.more)
        assertEquals("https://s.test/ch1#a", result.href)
        assertEquals("tok", result.token)
        assertEquals(3, result.stats.replaced)
        assertEquals(8, result.stats.appliedTotal)
        assertEquals(9, result.stats.scanned)
        assertEquals(2, result.stats.skipped["hidden"])
    }

    @Test fun domSettleWaitsForQuietThenScansOrTimesOut() {
        val tracker = DomSettleTracker(quietMs = 700, timeoutMs = 3000)
        val first = DomSignature(candidates = 5, textLen = 100, ready = true)
        assertEquals(SettleDecision.WAIT, tracker.offer(first, 0))
        assertEquals(SettleDecision.WAIT, tracker.offer(first, 400))
        assertEquals(SettleDecision.SCAN, tracker.offer(first, 700))

        tracker.reset()
        val changing = DomSignature(candidates = 5, textLen = 100, ready = true)
        assertEquals(SettleDecision.WAIT, tracker.offer(changing, 0))
        val changed = DomSignature(candidates = 8, textLen = 220, ready = true)
        assertEquals(SettleDecision.WAIT, tracker.offer(changed, 500))
        assertEquals(SettleDecision.WAIT, tracker.offer(changed, 900))
        assertEquals(SettleDecision.SCAN, tracker.offer(changed, 1200))

        tracker.reset()
        val notReady = DomSignature(candidates = 0, textLen = 0, ready = false)
        assertEquals(SettleDecision.WAIT, tracker.offer(notReady, 0))
        assertEquals(SettleDecision.WAIT, tracker.offer(notReady, 2500))
        assertEquals(SettleDecision.SCAN, tracker.offer(notReady, 3000))
    }
}
