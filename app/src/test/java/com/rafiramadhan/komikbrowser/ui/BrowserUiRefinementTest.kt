package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.browser.compactAddress
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BrowserUiRefinementTest {
    @get:Rule val compose = createComposeRule()

    private fun launch(): AppViewModel {
        val vm = AppViewModel(InMemoryKeyValueStore())
        compose.setContent { KomikBrowserTheme { KomikBrowserApp(viewModel = vm) } }
        return vm
    }

    @Test fun compactAddressShowsDomainAndPathWithoutScheme() {
        assertEquals("", compactAddress(""))
        assertEquals("example.com", compactAddress("https://www.example.com/"))
        assertEquals("example.com/bab/1?q=2", compactAddress("https://www.example.com/bab/1?q=2"))
        assertEquals("komik indo", compactAddress("komik indo"))
    }

    @Test fun toolbarKeepsQuickNavigationAndOpensNewTab() {
        val vm = launch()
        compose.onNodeWithTag("url-input").assertExists()
        compose.onNodeWithTag("nav-back").assertExists()
        compose.onNodeWithTag("nav-forward").assertExists()
        compose.onNodeWithTag("bookmark-button").assertExists()
        compose.onNodeWithTag("reading-mode-button").assertExists()
        compose.onNodeWithTag("tab-count-button").assertExists()
        compose.onNodeWithTag("menu-button").assertExists()

        compose.onNodeWithTag("nav-new-tab").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)
    }

    @Test fun tabStripAddButtonOpensTabAndHonorsSetting() {
        val vm = launch()
        compose.onNodeWithTag("tab-strip-add").assertExists()
        compose.onNodeWithTag("tab-strip-add").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        compose.runOnIdle { vm.updateSettings(vm.settings.copy(showTabStrip = false)) }
        compose.waitForIdle()
        compose.onNodeWithTag("tab-strip-add").assertDoesNotExist()
    }

    @Test fun readingModeHidesChromeAndExitPillRestoresIt() {
        launch()
        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-reading-mode").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("url-input").assertDoesNotExist()
        compose.onNodeWithTag("tab-strip-add").assertDoesNotExist()
        compose.onNodeWithTag("exit-reading-mode").assertExists()
        compose.onNodeWithTag("exit-reading-mode").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("url-input").assertExists()
        compose.onNodeWithTag("tab-strip-add").assertExists()
    }

    @Test fun findBarAcceptsQueryClearsAndCloses() {
        launch()
        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-find-in-page").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("find-input").assertExists()
        compose.onNodeWithTag("find-input").performTextInput("komik")
        compose.waitForIdle()
        compose.onNodeWithTag("find-clear").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("find-close").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("find-input").assertDoesNotExist()
    }
}
