package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController
import com.rafiramadhan.komikbrowser.adblock.DnsAdblockStorage
import com.rafiramadhan.komikbrowser.adblock.DohLookup
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.adblock.AdblockDnsSettingsScreen
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdblockDnsSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var storage: DnsAdblockStorage

    private fun launch(
        onApplyDns: (String, Boolean) -> Unit = { _, _ -> },
        onInternalDnsChange: (Boolean) -> Unit = {},
        internalDnsEnabled: Boolean = false,
    ): AdblockDnsController {
        storage = DnsAdblockStorage(InMemoryKeyValueStore())
        val controller = AdblockDnsController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            storage = storage,
            aiBaseUrlProvider = { "https://ai.test/v1" },
            lookupFn = { _, _ -> DohLookup(blocked = false, addresses = listOf("1.2.3.4"), ttlSeconds = 60) },
        )
        compose.setContent {
            KomikBrowserTheme {
                AdblockDnsSettingsScreen(
                    controller = controller,
                    onApplyDns = onApplyDns,
                    internalDnsEnabled = internalDnsEnabled,
                    onInternalDnsChange = onInternalDnsChange,
                )
            }
        }
        return controller
    }

    @Test fun saveAndUseEnablesToggleAndPersists() {
        val applied = mutableListOf<Pair<String, Boolean>>()
        launch(onApplyDns = { url, enabled -> applied += url to enabled })
        compose.onNodeWithTag("adblock-enable-toggle").assertIsOff()

        compose.onNodeWithTag("adblock-doh-url").performTextReplacement("https://dns.test/q")
        compose.onNodeWithTag("adblock-save-use").performScrollTo().performClick()
        compose.waitForIdle()

        assertTrue(storage.loadConfig().enabled)
        assertEquals("https://dns.test/q", storage.loadConfig().dohUrl)
        assertEquals(listOf("https://dns.test/q" to true), applied)
        compose.onNodeWithTag("adblock-filters").assertDoesNotExist()
        compose.onNodeWithTag("adblock-filter-url").assertDoesNotExist()
        compose.onNodeWithTag("adblock-update-filters").assertDoesNotExist()
        compose.onNodeWithText("dashboard uBlockDNS", substring = true).assertExists()
        compose.onNodeWithTag("adblock-enable-toggle").assertIsOn()
        compose.onNodeWithText("Pengaturan adblock disimpan.").assertExists()
    }

    @Test fun invalidDohUrlShowsErrorWithoutSaving() {
        launch()
        compose.onNodeWithTag("adblock-doh-url").performTextReplacement("tls://dns.test")
        compose.onNodeWithTag("adblock-save").performClick()
        compose.waitForIdle()

        assertEquals("", storage.loadConfig().dohUrl)
        compose.onNodeWithTag("adblock-message").assertExists()
        compose.onNodeWithText("DNS-over-TLS", substring = true).assertExists()
    }

    @Test fun testDnsShowsLatencyMessage() {
        launch()
        compose.onNodeWithTag("adblock-doh-url").performTextReplacement("https://dns.test/q")
        compose.onNodeWithTag("adblock-test").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("adblock-message").assertExists()
        compose.onNodeWithText("DNS terhubung", substring = true).assertExists()
    }

    @Test fun strictTogglePersistsAndCounterAndWhitelistRender() {
        val controller = launch()
        compose.onNodeWithTag("adblock-strict-toggle").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(storage.loadConfig().strictMode)

        controller.onRequestBlocked()
        controller.onRequestBlocked()
        controller.toggleSiteWhitelist("situs.test")
        compose.waitForIdle()

        compose.onNodeWithText("Iklan diblokir: 2").assertExists()
        compose.onNodeWithTag("adblock-whitelist-remove-situs.test").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(storage.whitelist().isEmpty())
    }

    @Test fun dnsPresetChipsFillUrlAndPersistOnSave() {
        launch()
        compose.onNodeWithTag("adblock-dns-google").assertExists()
        compose.onNodeWithTag("adblock-dns-cloudflare").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-doh-url").assertExists()
        compose.onNodeWithTag("adblock-save-use").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("https://cloudflare-dns.com/dns-query", storage.loadConfig().dohUrl)
        assertTrue(storage.loadConfig().enabled)
    }

    @Test fun customDnsOptionClearsFieldForProfileUrl() {
        launch()
        compose.onNodeWithTag("adblock-dns-quad9").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-dns-custom").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-doh-url").performTextReplacement("https://my.ublockdns.com/profilku")
        compose.onNodeWithTag("adblock-save").performClick()
        compose.waitForIdle()
        assertEquals("https://my.ublockdns.com/profilku", storage.loadConfig().dohUrl)
    }

    @Test fun internalDnsToggleInvokesCallback() {
        var changed: Boolean? = null
        launch(onInternalDnsChange = { changed = it })
        compose.onNodeWithTag("adblock-internal-dns-toggle").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(true, changed)
    }

    @Test fun trackerModeSegmentedPersists() {
        val controller = launch()
        assertEquals(
            com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode.NORMAL,
            controller.state.value.config.trackerBlockingMode,
        )
        compose.onNodeWithTag("adblock-tracker-mode-aggressive").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(
            com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode.AGGRESSIVE,
            storage.loadConfig().trackerBlockingMode,
        )
        compose.onNodeWithTag("adblock-tracker-mode-inactive").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(
            com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode.INACTIVE,
            storage.loadConfig().trackerBlockingMode,
        )
        compose.onNodeWithTag("adblock-tracker-mode-normal").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(
            com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode.NORMAL,
            storage.loadConfig().trackerBlockingMode,
        )
    }

    @Test fun filterListUiIsRemoved() {
        launch()
        compose.onNodeWithTag("adblock-filters").assertDoesNotExist()
        compose.onNodeWithTag("adblock-filter-url").assertDoesNotExist()
        compose.onNodeWithTag("adblock-update-filters").assertDoesNotExist()
    }
}
