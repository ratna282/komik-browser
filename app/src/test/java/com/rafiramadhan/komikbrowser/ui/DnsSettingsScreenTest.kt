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
import com.rafiramadhan.komikbrowser.ui.adblock.DnsSettingsScreen
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class DnsSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var storage: DnsAdblockStorage

    private fun launch(onInternalDnsChange: (Boolean) -> Unit = {}): AdblockDnsController {
        storage = DnsAdblockStorage(InMemoryKeyValueStore())
        val controller = AdblockDnsController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            storage = storage,
            aiBaseUrlProvider = { "https://ai.test/v1" },
            lookupFn = { _, _ -> DohLookup(blocked = false, addresses = listOf("1.2.3.4"), ttlSeconds = 60) },
        )
        compose.setContent {
            KomikBrowserTheme {
                DnsSettingsScreen(
                    controller = controller,
                    onInternalDnsChange = onInternalDnsChange,
                )
            }
        }
        return controller
    }

    @Test fun dnsToggleIsIndependentFromAdblockAndScreenHasNoTrackerControls() {
        launch()
        compose.onNodeWithTag("dns-settings-screen").assertIsDisplayed()
        compose.onNodeWithTag("adblock-enable-toggle").assertIsOff()
        compose.onNodeWithTag("adblock-enabled-toggle").assertDoesNotExist()
        compose.onNodeWithTag("adblock-save-filters").assertDoesNotExist()
        compose.onNodeWithTag("adblock-whitelist-remove-situs.test").assertDoesNotExist()

        compose.onNodeWithTag("adblock-doh-url").performTextReplacement("https://dns.test/q")
        compose.onNodeWithTag("adblock-save-use").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(storage.loadConfig().enabled)
        assertTrue(storage.loadConfig().adblockEnabled)
        assertEquals("https://dns.test/q", storage.loadConfig().dohUrl)
        compose.onNodeWithTag("adblock-enable-toggle").assertIsOn()
    }

    @Test fun presetsValidateAndTestDns() {
        launch()
        compose.onNodeWithTag("adblock-dns-cloudflare").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-save-use").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("https://cloudflare-dns.com/dns-query", storage.loadConfig().dohUrl)

        compose.onNodeWithTag("adblock-test").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("DNS terhubung", substring = true).assertExists()
    }

    @Test fun invalidUrlAndInternalToggleAndCacheClear() {
        var changed: Boolean? = null
        val controller = launch(onInternalDnsChange = { changed = it })
        compose.onNodeWithTag("adblock-doh-url").performTextReplacement("tls://dns.test")
        compose.onNodeWithTag("adblock-save").performClick()
        compose.waitForIdle()
        assertEquals("", storage.loadConfig().dohUrl)
        compose.onNodeWithTag("adblock-message").assertExists()

        compose.onNodeWithTag("adblock-strict-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("adblock-first-load-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("adblock-internal-dns-toggle").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(storage.loadConfig().strictMode)
        assertTrue(storage.loadConfig().blockFirstLoad3p)
        assertEquals(true, changed)
        compose.onNodeWithTag("adblock-clear-dns-cache").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("Cache DNS dihapus.", controller.state.value.testMessage)
    }

    @Test fun saveDoesNotFlipAdblockSwitch() {
        val controller = launch()
        controller.setAdblockEnabled(false)
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-doh-url").performTextReplacement("https://dns.test/q")
        compose.onNodeWithTag("adblock-save-use").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(storage.loadConfig().enabled)
        assertFalse(storage.loadConfig().adblockEnabled)
    }
}
