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
import com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.adblock.AdblockTrackerScreen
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
class AdblockTrackerScreenTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var storage: DnsAdblockStorage

    private fun launch(): AdblockDnsController {
        storage = DnsAdblockStorage(InMemoryKeyValueStore())
        val controller = AdblockDnsController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            storage = storage,
            aiBaseUrlProvider = { "https://ai.test/v1" },
            lookupFn = { _, _ -> DohLookup(blocked = false, addresses = listOf("1.2.3.4"), ttlSeconds = 60) },
        )
        compose.setContent {
            KomikBrowserTheme {
                AdblockTrackerScreen(controller = controller)
            }
        }
        return controller
    }

    @Test fun mainSwitchControlsOnlyAdblockNotDoh() {
        launch()
        compose.onNodeWithTag("adblock-tracker-screen").assertIsDisplayed()
        compose.onNodeWithTag("adblock-enabled-toggle").assertIsOn()
        compose.onNodeWithTag("adblock-enabled-toggle").performClick()
        compose.waitForIdle()
        assertFalse(storage.loadConfig().adblockEnabled)
        assertFalse(storage.loadConfig().enabled)
        compose.onNodeWithTag("adblock-enabled-toggle").assertIsOff()
        // DNS-only controls must not live on this screen.
        compose.onNodeWithTag("adblock-doh-url").assertDoesNotExist()
        compose.onNodeWithTag("adblock-strict-toggle").assertDoesNotExist()
        compose.onNodeWithTag("adblock-internal-dns-toggle").assertDoesNotExist()
    }

    @Test fun counterModeWhitelistAndFiltersWork() {
        val controller = launch()
        controller.onRequestBlocked()
        controller.onRequestBlocked()
        compose.waitForIdle()
        compose.onNodeWithText("Iklan diblokir: 2").assertExists()

        compose.onNodeWithTag("adblock-tracker-mode-aggressive").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(TrackerBlockingMode.AGGRESSIVE, storage.loadConfig().trackerBlockingMode)

        controller.toggleSiteWhitelist("situs.test")
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-whitelist-remove-situs.test").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(storage.whitelist().isEmpty())
    }

    @Test fun filterListPersistsUrlsAndCustomRules() {
        launch()
        compose.onNodeWithTag("adblock-filter-url").performScrollTo().performTextReplacement("https://list.test/a.txt")
        compose.onNodeWithTag("adblock-custom-block").performScrollTo().performTextReplacement("||iklan.test^")
        compose.onNodeWithTag("adblock-save-filters").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("https://list.test/a.txt"), storage.loadConfig().filterUrls)
        assertEquals("||iklan.test^", storage.loadConfig().customBlockRules)
    }

    @Test fun cosmeticAndPopupTogglesPersist() {
        launch()
        compose.onNodeWithTag("adblock-cosmetic-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("adblock-popup-toggle").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(storage.loadConfig().cosmeticHidingEnabled)
        assertFalse(storage.loadConfig().popupGuardEnabled)
    }
}
