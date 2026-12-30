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
    private var listError: Exception? = null
    private var listText = "||iklan.test^"
    private val fetchedUrls = mutableListOf<String>()

    private fun TestScope.newController(aiBaseUrl: String = "https://ai.test/v1"): AdblockDnsController =
        AdblockDnsController(
            scope = this,
            storage = storage,
            clockMs = { now },
            aiBaseUrlProvider = { aiBaseUrl },
            fetchList = { url ->
                fetchedUrls += url
                listError?.let { throw it }
                listText
            },
            lookupFn = { _, _ ->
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
        assertFalse(controller.save("http://dns.test/q", "||x.test^", enabled = true, strictMode = false))
        assertFalse(storage.loadConfig().enabled)
        assertTrue(controller.state.value.testMessage!!.contains("HTTPS"))

        assertTrue(controller.save("https://dns.test/q", "||iklan.test^", enabled = false, strictMode = true))
        val saved = storage.loadConfig()
        assertEquals("https://dns.test/q", saved.dohUrl)
        assertEquals("||iklan.test^", saved.filterText)
        assertFalse(saved.enabled)
        assertTrue(saved.strictMode)
        assertEquals(saved, controller.state.value.config)
    }

    @Test fun saveAndUseActivatesImmediately() = runTest {
        val controller = newController()
        assertTrue(controller.saveAndUse("https://dns.test/q", "||iklan.test^", strictMode = false))
        assertTrue(controller.state.value.config.enabled)
        assertTrue(controller.isHostBlocked("iklan.test"))
        assertTrue(controller.isHostBlocked("sub.iklan.test"))
        assertFalse(controller.isHostBlocked("aman.test"))
    }

    @Test fun enableRequiresValidStoredUrl() = runTest {
        val controller = newController()
        assertFalse(controller.setEnabled(true))
        assertFalse(controller.state.value.config.enabled)
        assertTrue(controller.state.value.testMessage!!.contains("wajib diisi"))

        controller.save("https://dns.test/q", "||iklan.test^", enabled = false, strictMode = false)
        assertTrue(controller.setEnabled(true))
        assertTrue(controller.state.value.config.enabled)
        assertTrue(controller.setEnabled(false))
        assertFalse(controller.state.value.config.enabled)
    }

    @Test fun whitelistBypassAiAndLocalHosts() = runTest {
        val controller = newController(aiBaseUrl = "https://api.ai.test/v1")
        controller.saveAndUse("https://dns.test/q", "||iklan.test^\n||ai.test^\n||dns.test^", strictMode = false)

        assertTrue(controller.isHostBlocked("iklan.test"))
        assertFalse(controller.isHostBlocked("localhost"))
        assertFalse(controller.isHostBlocked("127.0.0.1"))
        assertFalse(controller.isHostBlocked("dns.test"))
        assertFalse(controller.isHostBlocked("api.ai.test"))
        assertTrue(controller.isHostBlocked("sub.iklan.test", pageHost = "situs.test"))

        controller.toggleSiteWhitelist("situs.test")
        assertTrue(controller.isWhitelisted("situs.test"))
        assertFalse(controller.isHostBlocked("iklan.test", pageHost = "situs.test"))
        assertTrue(controller.isHostBlocked("iklan.test", pageHost = "lain.test"))

        controller.toggleSiteWhitelist("situs.test")
        assertFalse(controller.isWhitelisted("situs.test"))
    }

    @Test fun disabledConfigNeverBlocks() = runTest {
        val controller = newController()
        controller.save("https://dns.test/q", "||iklan.test^", enabled = false, strictMode = false)
        assertFalse(controller.isHostBlocked("iklan.test"))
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

    @Test fun updateFiltersFetchesPersistsAndReportsErrors() = runTest {
        val controller = newController()
        controller.updateFilters("ftp://list.test/hosts")
        advanceUntilIdle()
        assertFalse(controller.state.value.testOk)
        assertTrue(controller.state.value.testMessage!!.contains("http"))

        controller.updateFilters("https://list.test/hosts.txt")
        advanceUntilIdle()
        assertEquals(listOf("https://list.test/hosts.txt"), fetchedUrls)
        assertTrue(storage.loadConfig().filterText.contains("iklan.test"))
        assertTrue(controller.state.value.testOk)
        assertTrue(controller.state.value.testMessage!!.contains("1 baris"))

        listError = AdblockException("Gagal mengambil daftar filter: HTTP 404")
        controller.updateFilters("https://list.test/lain.txt")
        advanceUntilIdle()
        assertFalse(controller.state.value.testOk)
        assertEquals("Gagal mengambil daftar filter: HTTP 404", controller.state.value.testMessage)
    }

    @Test fun resolveHostFailOpenWithWarningAndStrictFailClosed() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", "", strictMode = false)
        lookupError = AdblockException("Gagal menghubungi server DNS.")
        val loose = controller.resolveHost("a.test")
        assertEquals(DohLookup(false, emptyList(), 0), loose)
        assertFalse(controller.state.value.dnsHealthy)
        advanceUntilIdle()
        assertTrue(controller.state.value.testMessage!!.contains("DNS Adblock gagal"))

        controller.saveAndUse("https://dns.test/q", "", strictMode = true)
        val strict = controller.resolveHost("a.test")
        assertTrue(strict!!.blocked)

        lookupError = null
        controller.saveAndUse("https://dns.test/q", "", strictMode = false)
        val ok = controller.resolveHost("a.test")
        assertFalse(ok!!.blocked)
        assertTrue(controller.state.value.dnsHealthy)
    }

    @Test fun shouldBlockSyncUsesCachedDohResult() = runTest {
        val controller = newController()
        controller.saveAndUse("https://dns.test/q", "||iklan.test^", strictMode = false)
        assertTrue(controller.shouldBlockSync("iklan.test", pageHost = "halaman.test"))
        assertFalse(controller.shouldBlockSync("cdn.test", pageHost = "halaman.test"))
        cachedBlocked = "cdn.test"
        assertTrue(controller.shouldBlockSync("cdn.test", pageHost = "halaman.test"))
        cacheCleanup()
    }

    private fun cacheCleanup() {
        cachedBlocked = null
    }
}
