package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.browser.compactAddress
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun overflowMenuShowsQuickActionsAndDistinctSettingsLabels() {
        launch()
        compose.onNodeWithTag("menu-button").performClick()
        compose.waitForIdle()
        listOf(
            "menu-quick-bookmark",
            "menu-share",
            "menu-copy-link",
            "menu-quick-reload",
            "menu-quick-find",
            "menu-settings",
            "menu-browser-settings",
            "menu-translator",
            "menu-find-in-page",
            "menu-reading-mode",
            "menu-desktop-mode",
            "menu-toggle-adblock",
            "menu-adblock-status",
            "menu-adblock-pause-site",
            "menu-adblock-log",
            "menu-adblock-settings",
            "menu-proxy-settings",
            "menu-bookmarks",
            "menu-private-tab",
            "menu-history",
            "menu-downloads",
        ).forEach { tag -> compose.onNodeWithTag(tag).assertExists() }
        compose.onNodeWithText("Pengaturan Aplikasi").assertExists()
        compose.onNodeWithText("Pengaturan Browser").assertExists()
    }

    @Test fun tabSwitcherSegmentsAndCloseAllPrivateAskForConfirmation() {
        val vm = launch()
        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-switcher").assertExists()
        compose.onNodeWithText("Tab Normal (1)").assertExists()
        compose.onNodeWithText("Tab Pribadi (0)").assertExists()

        compose.onNodeWithTag("new-private-tab").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tab Normal (1)").assertExists()
        compose.onNodeWithText("Tab Pribadi (1)").assertExists()

        compose.onNodeWithTag("tab-close-all-private").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-dialog").assertExists()
        compose.onNodeWithTag("confirm-cancel").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        compose.onNodeWithTag("tab-close-all-private").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-action").performClick()
        compose.waitForIdle()
        val remaining = vm.browserController.tabs.value.tabs
        assertEquals(1, remaining.size)
        assertFalse(remaining.any { it.isPrivate })
    }

    @Test fun newTabHomeShowsQuickActionsSpeedDialAndRecentCard() {
        val vm = launch()
        compose.runOnIdle {
            repeat(8) { index ->
                vm.toggleBookmark("https://site$index.test/page", "Judul $index")
            }
            repeat(5) { index ->
                vm.historyStore.add("https://hist$index.test/page", "Riwayat $index", isPrivate = false)
            }
            vm.refreshHistory()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertExists()
        compose.onNodeWithTag("home-search-go").assertExists()
        compose.onNodeWithTag("txt-open-button").assertExists()
        compose.onNodeWithTag("home-quick-bookmarks").assertExists()
        compose.onNodeWithTag("home-quick-history").assertExists()
        compose.onNodeWithTag("home-quick-downloads").assertExists()
        repeat(8) { index -> compose.onNodeWithTag("home-bookmark-$index").assertExists() }
        repeat(5) { index -> compose.onNodeWithTag("home-history-$index").assertExists() }
        compose.onNodeWithTag("home-history-all", useUnmergedTree = true).assertExists()

        compose.onNodeWithTag("home-quick-history").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Riwayat 4").assertExists()
    }

    @Test fun tabSwitcherNewTabButtonOpensTabAndShowsActiveBadge() {
        val vm = launch()
        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-new").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        val activeId = vm.browserController.tabs.value.activeTabId!!
        compose.onNodeWithTag("tab-row-$activeId").assertExists()
        compose.onNodeWithTag("tab-active-badge-$activeId", useUnmergedTree = true).assertExists()
    }
}
