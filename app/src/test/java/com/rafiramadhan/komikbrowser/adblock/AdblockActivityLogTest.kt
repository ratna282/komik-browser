package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdblockActivityLogTest {
    private var now = 1_000L
    private val log = AdblockActivityLog(clockMs = { now })

    @Test fun recordsNewestFirstWithTimestampAndSource() {
        log.record("Komik.test", "ads.test", ActivityDecision.BLOCKED, ActivitySource.FILTER_LIST)
        now = 2_000L
        log.record("komik.test", "cdn.test", ActivityDecision.ALLOWED, ActivitySource.WHITELIST)

        val all = log.all()
        assertEquals(2, all.size)
        assertEquals("cdn.test", all[0].requestHost)
        assertEquals(2_000L, all[0].timestampMs)
        assertEquals(ActivitySource.WHITELIST, all[0].source)
        assertEquals("komik.test", all[1].pageHost)
        assertEquals(ActivityDecision.BLOCKED, all[1].decision)
        assertEquals(1_000L, all[1].timestampMs)
    }

    @Test fun ringBufferKeepsAtMost200NewestEntries() {
        repeat(250) { i ->
            now = i.toLong()
            log.record("page.test", "host$i.test", ActivityDecision.BLOCKED, ActivitySource.BUILT_IN)
        }
        assertEquals(200, log.size())
        assertEquals("host249.test", log.all().first().requestHost)
        assertEquals("host50.test", log.all().last().requestHost)
    }

    @Test fun filterAndClearWork() {
        log.record("a.test", "ads.test", ActivityDecision.BLOCKED, ActivitySource.CUSTOM)
        log.record("a.test", "ok.test", ActivityDecision.ALLOWED, ActivitySource.WHITELIST)
        log.record("a.test", "b.test", ActivityDecision.BYPASS, ActivitySource.WHITELIST)

        assertEquals(1, log.filtered(ActivityFilter.BLOCKED).size)
        assertEquals(1, log.filtered(ActivityFilter.ALLOWED).size)
        assertEquals(3, log.filtered(ActivityFilter.ALL).size)

        log.clear()
        assertTrue(log.all().isEmpty())
    }

    @Test fun recordsAllDecisionAndSourceKinds() {
        ActivityDecision.entries.forEach { decision ->
            ActivitySource.entries.forEach { source ->
                log.record("p.test", "r.test", decision, source)
            }
        }
        assertEquals(ActivityDecision.entries.size * ActivitySource.entries.size, log.size())
    }

    @Test fun controllerLogsBlockedAndWhitelistedDecisions() {
        val controller = AdblockDnsController(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            storage = DnsAdblockStorage(com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore()),
        )
        controller.toggleSiteWhitelist("izin.test")
        controller.isRequestBlocked("https://doubleclick.net/x.js", "situs.test")
        controller.isRequestBlocked("https://cdn.izin.test/a.js", "izin.test")
        val log = controller.activityLog.all()
        assertTrue(log.any { it.requestHost == "doubleclick.net" && it.decision == ActivityDecision.BLOCKED })
        assertTrue(log.any { it.requestHost == "cdn.izin.test" && it.source == ActivitySource.WHITELIST && it.decision == ActivityDecision.ALLOWED })
        controller.clearActivityLog()
        assertTrue(controller.activityLog.all().isEmpty())
    }
}
