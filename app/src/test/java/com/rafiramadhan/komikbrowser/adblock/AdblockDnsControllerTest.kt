package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdblockDnsControllerTest {
    private val store = InMemoryKeyValueStore()
    private val storage = DnsAdblockStorage(store)
    private var now = 0L
    private var lookupDelay = 0L
    private var lookupError: Exception? = null
    private var lookupResult = DohLookup(blocked = false, addresses = listOf("1.2.3.4"), ttlSeconds = 60)
    private var gate: CompletableDeferred<Unit>? = null
    private var cachedBlocked: String? = null
    private val lookupHosts = mutableListOf<String>()

    private fun TestScope.newController(
        aiBaseUrl: String = "https://ai.test/v1",
        proxyHost: String = "",
    ): AdblockDnsController =
        AdblockDnsController(
            scope = this,
            storage = storage,
            clockMs = { now },
            aiBaseUrlProvider = { aiBaseUrl },
            proxyHostProvider = { proxyHost },
            lookupFn = { _, host ->
                lookupHosts += host
                gate?.await()
                now += lookupDelay
                lookupError?.let { throw it }
                lookupResult
            },
            cachedLookupFn = { host -> if (host == cachedBlocked) DohLookup(true, emptyList(), 60) else null },
        )

    @Test fun validateDohUrlRejectsUnsupportedSchemesAndIpAddresses() {
        val controller = TestScope().newController()
        assertNull(controller.validateDohUrl("https://dns.google/dns-query"))
        assertNull(controller.validateDohUrl("  https://doh.example/dns-query  "))
        assertEquals("URL DoH wajib diisi.", controller.validateDohUrl("  "))
        assertTrue(controller.validateDohUrl("tls://dns.google")!!.contains("tls://"))
        assertTrue(controller.validateDohUrl("udp://1.1.1.1")!!.contains("HTTPS"))
        assertTrue(controller.validateDohUrl("http://dns.google/dns-query")!!.contains("HTTPS"))
        assertTrue(controller.validateDohUrl("https://8.8.8.8/dns-query")!!.contains("bukan alamat IP"))
        assertTrue(controller.validateDohUrl("https://[2001:4860:4860::8888]/dns-query")!!.contains("bukan alamat IP"))
        assertTrue(controller.validateDohUrl("https://localhost/dns-query")!!.contains("nama host"))
        assertTrue(controller.validateDohUrl("https:///tanpa-host")!!.contains("tidak valid"))
    }

    @Test fun testDnsMeasuresLatencyAndFormatsMessage() = runTest {
        val controller = newController()
        now = 0L
        lookupDelay = 342L
        controller.testDns("https://dns.google/dns-query")
        advanceUntilIdle()
        assertEquals("DNS terhubung (342 ms).", controller.state.value.testMessage)
        assertTrue(controller.state.value.testOk)
        assertFalse(controller.state.value.isTesting)

        now = 0L
        lookupDelay = 1250L
        controller.testDns("https://dns.google/dns-query")
        advanceUntilIdle()
        assertEquals("DNS terhubung (1,25 dtk).", controller.state.value.testMessage)

        now = 0L
        lookupDelay = 185L
        lookupError = AdblockException("Gagal menghubungi server DNS.")
        controller.testDns("https://dns.google/dns-query")
        advanceUntilIdle()
        assertEquals("Gagal menghubungi server DNS. (185 ms)", controller.state.value.testMessage)
        assertFalse(controller.state.value.testOk)
    }

    @Test fun testDnsValidationFailureAndRetestResetState() = runTest {
        val controller = newController()
        lookupDelay = 10L
        controller.testDns("https://dns.google/dns-query")
        advanceUntilIdle()
        assertTrue(controller.state.value.testOk)

        controller.testDns("tls://dns.google")
        advanceUntilIdle()
        assertFalse(controller.state.value.testOk)
        assertTrue(controller.state.value.testMessage!!.contains("tls://"))
        assertFalse(controller.state.value.isTesting)
    }

    @Test fun saveValidatesPersistsAndRejectsInvalid() = runTest {
        val controller = newController()
        assertFalse(controller.save("http://dns.test/q", enabled = true, strictMode = false))
        assertFalse(storage.loadConfig().enabled)
        assertTrue(controller.state.value.testMessage!!.contains("HTTPS"))

        assertTrue(controller.save("https://dns.test/q", enabled = false, strictMode = true))
        val saved = storage.loadConfig()
        assertEquals("https://dns.test/q", saved.dohUrl)
        assertFalse(saved.enabled)
        assertTrue(saved.strictMode)
        assertEquals(saved, controller.state.value.config)
    }

    @Test fun saveAndUseActivatesImmediately() = runTest {
        val controller = newController()
        assertTrue(controller.saveAndUse("https://dns.test/q", strictMode = false))
        assertTrue(controller.state.value.config.enabled)
        cachedBlocked = "iklan.test"
        assertTrue(controller.isHostBlocked("iklan.test"))
        assertFalse(controller.isHostBlocked("aman.test"))
        advanceUntilIdle()
        cacheCleanup()
    }

    @Test fun enableRequiresValidStoredUrl() = runTest {
        val controller = newController()
        assertFalse(controller.setEnabled(true))
        assertFalse(controller.state.value.config.enabled)
        assertTrue(controller.state.value.testMessage!!.contains("wajib diisi"))

        controller.save("https://dns.test/q", enabled = false, strictMode = false)
        assertTrue(controller.setEnabled(true))
        assertTrue(controller.state.value.config.enabled)
        assertTrue(controller.setEnabled(false))
        assertFalse(controller.state.value.config.enabled)
    }

    @Test fun whitelistBypassAiAndLocalHosts() = runTest {
        val controller = newController(aiBaseUrl = "https://api.ai.test/v1")
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        cachedBlocked = "iklan.test"

        assertTrue(controller.isHostBlocked("iklan.test"))
        assertFalse(controller.isHostBlocked("localhost"))
        assertFalse(controller.isHostBlocked("127.0.0.1"))
        assertFalse(controller.isHostBlocked("dns.test"))
        assertFalse(controller.isHostBlocked("api.ai.test"))
        assertFalse(controller.isHostBlocked("sub.iklan.test", pageHost = "situs.test"))

        controller.toggleSiteWhitelist("situs.test")
        assertTrue(controller.isWhitelisted("situs.test"))
        assertFalse(controller.isHostBlocked("iklan.test", pageHost = "situs.test"))
        assertTrue(controller.isHostBlocked("iklan.test", pageHost = "lain.test"))

        controller.toggleSiteWhitelist("situs.test")
        assertFalse(controller.isWhitelisted("situs.test"))
        advanceUntilIdle()
        cacheCleanup()
    }

    @Test fun disabledConfigNeverBlocks() = runTest {
        val controller = newController()
        controller.save("https://dns.test/q", enabled = false, strictMode = false)
        assertFalse(controller.isHostBlocked("iklan.test"))
        advanceUntilIdle()
        assertTrue(lookupHosts.isEmpty())
        assertNull(controller.resolveHost("iklan.test"))
    }

    @Test fun counterIncrementsAndPersists() = runTest {
        val controller = newController()
        controller.onRequestBlocked()
        controller.onRequestBlocked()
        assertEquals(2, controller.state.value.blockedCount)
        assertEquals(2, storage.blockedCount())
        controller.refresh()
        assertEquals(2, controller.state.value.blockedCount)
    }

    @Test fun unknownHostWarmsCacheThenBlocksWhenDnsSaysBlocked() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        lookupResult = DohLookup(blocked = true, addresses = emptyList(), ttlSeconds = 60)

        // First sync check: nothing cached yet, request is allowed but a
        // background DNS lookup must start.
        assertFalse(controller.isHostBlocked("iklan.test"))
        advanceUntilIdle()
        assertEquals(listOf("iklan.test"), lookupHosts)

        // Once the resolver cache holds the blocked answer, sync checks block.
        cachedBlocked = "iklan.test"
        assertTrue(controller.isHostBlocked("iklan.test"))
        cacheCleanup()
        lookupResult = DohLookup(blocked = false, addresses = listOf("1.2.3.4"), ttlSeconds = 60)
    }

    @Test fun strictModeBlocksHostAfterWarmLookupFails() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", strictMode = true)
        lookupError = AdblockException("Gagal menghubungi server DNS.")
        assertFalse(controller.isHostBlocked("iklan.test"))
        advanceUntilIdle()
        assertTrue(controller.isHostBlocked("iklan.test"))
        lookupError = null
    }

    @Test fun builtInTrackerBlockingWorksEvenWhenDnsAdblockDisabled() = runTest {
        val controller = newController()
        assertFalse(controller.state.value.config.enabled)
        assertEquals(TrackerBlockingMode.NORMAL, controller.state.value.config.trackerBlockingMode)
        assertTrue(controller.isHostBlocked("doubleclick.net"))
        assertTrue(controller.isHostBlocked("ads.doubleclick.net"))
        assertFalse(controller.isHostBlocked("www.google-analytics.com"))
        assertFalse(controller.isHostBlocked("example.com"))
        advanceUntilIdle()
        assertTrue(lookupHosts.isEmpty())

        controller.setTrackerBlockingMode(TrackerBlockingMode.AGGRESSIVE)
        assertTrue(controller.isHostBlocked("www.google-analytics.com"))
        assertEquals(TrackerBlockingMode.AGGRESSIVE, storage.loadConfig().trackerBlockingMode)

        controller.setTrackerBlockingMode(TrackerBlockingMode.INACTIVE)
        assertFalse(controller.isHostBlocked("doubleclick.net"))
        assertEquals(TrackerBlockingMode.INACTIVE, storage.loadConfig().trackerBlockingMode)

        controller.setTrackerBlockingMode(TrackerBlockingMode.NORMAL)
        assertTrue(controller.isHostBlocked("doubleclick.net"))
        assertEquals(TrackerBlockingMode.NORMAL, storage.loadConfig().trackerBlockingMode)
    }

    @Test fun whitelistBypassesBuiltInTrackerBlocking() = runTest {
        val controller = newController()
        controller.toggleSiteWhitelist("situs.test")
        assertFalse(controller.isHostBlocked("doubleclick.net", pageHost = "situs.test"))
        assertTrue(controller.isHostBlocked("doubleclick.net", pageHost = "lain.test"))
    }

    @Test fun resolveHostFailOpenWithWarningAndStrictFailClosed() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        lookupError = AdblockException("Gagal menghubungi server DNS.")
        val loose = controller.resolveHost("a.test")
        assertEquals(DohLookup(false, emptyList(), 0), loose)
        assertFalse(controller.state.value.dnsHealthy)
        advanceUntilIdle()
        assertTrue(controller.state.value.testMessage!!.contains("DNS Adblock gagal"))

        controller.saveAndUse("https://dns.test/q", strictMode = true)
        val strict = controller.resolveHost("a.test")
        assertTrue(strict!!.blocked)

        lookupError = null
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        val ok = controller.resolveHost("a.test")
        assertFalse(ok!!.blocked)
        assertTrue(controller.state.value.dnsHealthy)
    }

    @Test fun shouldBlockSyncUsesCachedDohResult() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        assertFalse(controller.shouldBlockSync("iklan.test", pageHost = "halaman.test"))
        advanceUntilIdle()
        assertFalse(controller.shouldBlockSync("cdn.test", pageHost = "halaman.test"))
        cachedBlocked = "cdn.test"
        assertTrue(controller.shouldBlockSync("cdn.test", pageHost = "halaman.test"))
        cacheCleanup()
    }

    @Test fun customHttpsDohHostOutsideLegacyAllowlistIsAccepted() = runTest {
        val controller = newController()
        assertNull(controller.validateDohUrl("https://doh.custom-host.example/dns-query"))
        assertTrue(controller.saveAndUse("https://doh.custom-host.example/dns-query", strictMode = false))
        assertEquals("https://doh.custom-host.example/dns-query", storage.loadConfig().dohUrl)
        assertTrue(controller.state.value.config.enabled)
    }

    @Test fun requestBlockingFollowsPriorityOrderAndExceptions() = runTest {
        storage.saveConfig(
            AdblockConfig(
                customBlockRules = "||custom.test^\n||ai.test^\n||proxytest^\n",
                customAllowRules = "@@||custom.test/ok.js",
                filterUrls = listOf("https://list.test/f.txt"),
            ),
        )
        FilterListCache(store).save(FilterCacheEntry("https://list.test/f.txt", "||filter.test^"))
        val controller = newController(proxyHost = "proxytest")
        controller.toggleSiteWhitelist("situs.test")

        assertFalse(controller.isRequestBlocked("https://custom.test/x", pageHost = "situs.test"))
        assertFalse(controller.isRequestBlocked("https://ai.test/x", pageHost = "halaman.test"))
        assertFalse(controller.isRequestBlocked("https://proxytest/x", pageHost = "halaman.test"))
        assertTrue(controller.isRequestBlocked("https://custom.test/x", pageHost = "halaman.test"))
        assertFalse(controller.isRequestBlocked("https://custom.test/ok.js", pageHost = "halaman.test"))
        assertTrue(controller.isRequestBlocked("https://sub.filter.test/a.js", pageHost = "halaman.test"))
        assertTrue(controller.isRequestBlocked("https://doubleclick.net/a.js", pageHost = "halaman.test"))
        assertFalse(controller.isRequestBlocked("https://doubleclick.net/a.js", pageHost = "situs.test"))
        assertFalse(controller.isRequestBlocked("https://example.com/a.js", pageHost = "halaman.test"))
    }

    @Test fun antiBotCaptchaAndChallengeHostsAreAlwaysAllowedUnlessManuallyBlocked() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        cachedBlocked = "challenges.cloudflare.com"
        assertFalse(controller.isRequestBlocked("https://challenges.cloudflare.com/cdn-cgi/challenge-platform/x", pageHost = "situs.test"))
        assertFalse(controller.isRequestBlocked("https://www.google.com/recaptcha/api.js", pageHost = "situs.test"))
        assertFalse(controller.isRequestBlocked("https://hcaptcha.com/1/api.js", pageHost = "situs.test"))
        assertFalse(controller.isRequestBlocked("https://cdn-cgi.example/scripts/x.js", pageHost = "situs.test"))

        // Aturan kustom pengguna tetap menang atas bypass anti-bot (pemblokiran manual eksplisit).
        storage.saveConfig(
            storage.loadConfig().copy(
                customBlockRules = "||hcaptcha.com^\n||cdn.example/cdn-cgi/^\n",
            ),
        )
        controller.refresh()
        controller.refreshFilterEngine()
        assertTrue(controller.isRequestBlocked("https://hcaptcha.com/1/api.js", pageHost = "situs.test"))
        assertTrue(controller.isRequestBlocked("https://cdn.example/cdn-cgi/challenge-platform/x", pageHost = "situs.test"))
        cacheCleanup()
    }

    @Test fun requestBlockingFallsBackToDnsAndWarmCache() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        assertFalse(controller.isRequestBlocked("https://cdn.test/a.js", pageHost = "halaman.test"))
        advanceUntilIdle()
        assertTrue(lookupHosts.contains("cdn.test"))
        cachedBlocked = "cdn.test"
        assertTrue(controller.isRequestBlocked("https://cdn.test/a.js", pageHost = "halaman.test"))
        cacheCleanup()
    }

    @Test fun updateFilterSettingsPersistsAndAppliesCustomRules() = runTest {
        val controller = newController()
        assertTrue(
            controller.updateFilterSettings(
                filterUrls = listOf("https://list.test/f.txt"),
                customBlockRules = "||baru.test^",
                customAllowRules = "",
                autoUpdateFilters = true,
            ),
        )
        val config = storage.loadConfig()
        assertEquals(listOf("https://list.test/f.txt"), config.filterUrls)
        assertEquals("||baru.test^", config.customBlockRules)
        assertTrue(config.autoUpdateFilters)
        assertTrue(controller.isRequestBlocked("https://baru.test/x", pageHost = "halaman.test"))
        assertFalse(controller.updateFilterSettings(listOf("http://bukan-https.test/f.txt"), "", "", true))
        assertEquals(listOf("https://list.test/f.txt"), storage.loadConfig().filterUrls)
    }

    @Test fun refreshedFilterCacheIsPickUpAfterInvalidation() = runTest {
        val controller = newController()
        controller.updateFilterSettings(listOf("https://list.test/f.txt"), "", "", true)
        assertFalse(controller.isRequestBlocked("https://awal.test/x", pageHost = "halaman.test"))
        FilterListCache(store).save(FilterCacheEntry("https://list.test/f.txt", "||awal.test^"))
        controller.refreshFilterEngine()
        assertTrue(controller.isRequestBlocked("https://awal.test/x", pageHost = "halaman.test"))
        FilterListCache(store).save(FilterCacheEntry("https://list.test/f.txt", "||baru.test^"))
        assertFalse(controller.isRequestBlocked("https://baru.test/x", pageHost = "halaman.test"))
        controller.refreshFilterEngine()
        assertTrue(controller.isRequestBlocked("https://baru.test/x", pageHost = "halaman.test"))
    }

    private fun cacheCleanup() {
        cachedBlocked = null
    }

    @Test fun adblockAndDohTogglesAreIndependentAcrossFourCombinations() = runTest {
        val controller = newController()
        cachedBlocked = "tracker.test"
        controller.updateFilterSettings(
            filterUrls = emptyList(),
            customBlockRules = "||custom-iklan.test^",
            customAllowRules = "",
            autoUpdateFilters = false,
        )

        // adblock ON, DoH OFF: filter + built-in work, DoH cache ignored.
        controller.setAdblockEnabled(true)
        controller.setDohEnabled(false)
        assertFalse(controller.state.value.config.enabled)
        assertTrue(controller.isHostBlocked("doubleclick.net"))
        assertTrue(controller.isHostBlocked("custom-iklan.test"))
        assertFalse(controller.isHostBlocked("tracker.test"))

        // adblock ON, DoH ON: both active.
        controller.saveAndUse("https://dns.test/q", strictMode = false)
        assertTrue(controller.state.value.config.adblockEnabled)
        assertTrue(controller.state.value.config.enabled)
        assertTrue(controller.isHostBlocked("doubleclick.net"))
        assertTrue(controller.isHostBlocked("custom-iklan.test"))
        assertTrue(controller.isHostBlocked("tracker.test"))

        // adblock OFF, DoH ON: only DNS cache blocks; built-in/filter disabled.
        controller.setAdblockEnabled(false)
        assertTrue(controller.state.value.config.enabled)
        assertFalse(controller.isHostBlocked("doubleclick.net"))
        assertFalse(controller.isHostBlocked("custom-iklan.test"))
        assertTrue(controller.isHostBlocked("tracker.test"))

        // adblock OFF, DoH OFF: pure browser, nothing blocked.
        controller.setDohEnabled(false)
        assertFalse(controller.isHostBlocked("doubleclick.net"))
        assertFalse(controller.isHostBlocked("custom-iklan.test"))
        assertFalse(controller.isHostBlocked("tracker.test"))
        assertEquals(emptyList<String>(), controller.cosmeticSelectors("situs.test"))
        advanceUntilIdle()
    }

    @Test fun disabledAdblockSkipsCosmeticHidingAndPopupGuard() = runTest {
        val controller = newController()
        controller.setCosmeticHidingEnabled(true)
        controller.setPopupGuardEnabled(true)
        controller.updateFilterSettings(
            filterUrls = emptyList(),
            customBlockRules = "",
            customAllowRules = "",
            autoUpdateFilters = false,
        )
        controller.setAdblockEnabled(false)
        assertFalse(controller.state.value.config.adblockEnabled)
        assertTrue(controller.state.value.config.cosmeticHidingEnabled)
        assertEquals(emptyList<String>(), controller.cosmeticSelectors("situs.test"))
        advanceUntilIdle()
    }
}
