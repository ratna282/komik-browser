package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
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
class AppRoutesTest {
    @get:Rule val compose = createComposeRule()

    private fun launch(): AppViewModel {
        val vm = AppViewModel(InMemoryKeyValueStore())
        compose.setContent {
            KomikBrowserTheme {
                KomikBrowserApp(viewModel = vm)
            }
        }
        return vm
    }

    @Test fun menuRoutesAndSettingsItemsOpenAndBackReturnsToParent() {
        launch()

        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-translator").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-title").assertIsDisplayed()
        compose.onNodeWithTag("page-translator-panel").assertExists()
        compose.onNodeWithTag("url-input").assertExists()
        compose.onNodeWithTag("page-translator-close").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-panel").assertDoesNotExist()
        compose.onNodeWithTag("url-input").assertExists()

        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Penerjemah AI").assertIsDisplayed()

        compose.onNodeWithText("Penerjemah AI").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("ai-base-url").assertIsDisplayed()
        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Penerjemah AI").assertIsDisplayed()

        compose.onNodeWithText("Blokir Iklan & Pelacak").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-tracker-screen").assertIsDisplayed()
        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Penerjemah AI").assertIsDisplayed()

        compose.onNodeWithText("DNS Aman (DoH)").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("DNS langsung").assertIsDisplayed()
        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Penerjemah AI").assertIsDisplayed()

        compose.onNodeWithText("Proxy").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Gunakan proxy untuk browser").assertIsDisplayed()
        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Penerjemah AI").assertIsDisplayed()

        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("url-input").assertExists()
    }

    @Test fun translatorToAiSettingsBackReturnsToTranslatorThenSettings() {
        launch()

        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Buka Penerjemah").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Terjemahkan").assertIsDisplayed()

        compose.onNodeWithContentDescription("Pengaturan AI").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("ai-base-url").assertIsDisplayed()
        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Terjemahkan").assertIsDisplayed()

        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Buka Penerjemah").assertExists()
    }

    @Test fun privateTabOverflowMenuSettingsAndBackKeepsPrivateTab() {
        val vm = launch()
        compose.onNodeWithTag("tab-count-button").performClick()
        compose.onNodeWithTag("tab-menu").performClick()
        compose.onNodeWithTag("new-private-tab").performClick()
        compose.waitForIdle()
        val privateId = vm.browserController.tabs.value.activeTabId!!
        assertTrue(vm.browserController.tabs.value.activeTab!!.isPrivate)

        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Penerjemah AI").assertIsDisplayed()

        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        assertEquals(privateId, vm.browserController.tabs.value.activeTabId)
        assertTrue(vm.browserController.tabs.value.activeTab!!.isPrivate)
        compose.onNodeWithTag("url-input").assertExists()
    }
}
