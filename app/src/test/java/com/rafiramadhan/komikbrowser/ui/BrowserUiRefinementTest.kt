package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onFirst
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

    @Test fun toolbarHasSingleChromeRowAndHomeOpensNewTab() {
        val vm = launch()
        compose.onNodeWithTag("nav-home").assertExists()
        compose.onNodeWithTag("url-input").assertExists()
        compose.onNodeWithTag("tab-count-button").assertExists()
        compose.onNodeWithTag("menu-button").assertExists()
        // Baris aksi kedua lama sudah dihapus dari layar.
        listOf("nav-back", "nav-forward", "bookmark-button", "reading-mode-button", "nav-new-tab").forEach { tag ->
            compose.onNodeWithTag(tag).assertDoesNotExist()
        }

        compose.onNodeWithTag("nav-home").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)
    }

    @Test fun tabStripIsOffByDefaultOnPhonesAndHonorsSetting() {
        val vm = launch()
        compose.onNodeWithTag("tab-strip-add").assertDoesNotExist()
        compose.runOnIdle { vm.updateSettings(vm.settings.copy(showTabStrip = true)) }
        compose.waitForIdle()
        compose.onNodeWithTag("tab-strip-add").assertExists()
        compose.onNodeWithTag("tab-strip-add").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        compose.runOnIdle { vm.updateSettings(vm.settings.copy(showTabStrip = false)) }
        compose.waitForIdle()
        compose.onNodeWithTag("tab-strip-add").assertDoesNotExist()
    }

    @Test fun readingModeHidesChromeAndShowBarPillRestoresIt() {
        launch()
        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-reading-mode").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("url-input").assertDoesNotExist()
        compose.onNodeWithTag("exit-reading-mode").assertExists()
        compose.onNodeWithText("Tampilkan bar").assertExists()
        compose.onNodeWithTag("exit-reading-mode").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("url-input").assertExists()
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

    @Test fun overflowMenuShowsChromeQuickStripAndVerticalItems() {
        launch()
        compose.onNodeWithTag("menu-button").performClick()
        compose.waitForIdle()
        listOf(
            "nav-back",
            "nav-forward",
            "bookmark-button",
            "nav-reload-stop",
            "menu-new-tab",
            "menu-private-tab",
            "menu-translator",
            "menu-adblock-settings",
            "menu-history",
            "menu-downloads",
            "menu-bookmarks",
            "menu-share",
            "menu-copy-link",
            "menu-find-in-page",
            "menu-desktop-mode",
            "menu-reading-mode",
            "menu-settings",
        ).forEach { tag -> compose.onNodeWithTag(tag).assertExists() }
        compose.onNodeWithText("Blokir Iklan & Pelacak (0 diblokir)").assertExists()
    }

    @Test fun tabSwitcherGridSegmentsAndCloseAllPrivateAskForConfirmation() {
        val vm = launch()
        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-switcher").assertExists()
        compose.onNodeWithTag("tab-grid").assertExists()
        compose.onNodeWithText("Tab Normal (1)").assertExists()
        compose.onNodeWithText("Tab Samaran (0)").assertExists()

        compose.onNodeWithTag("tab-menu").performClick()
        compose.onNodeWithTag("new-private-tab").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tab Normal (1)").assertExists()
        compose.onNodeWithText("Tab Samaran (1)").assertExists()

        compose.onNodeWithTag("tab-menu").performClick()
        compose.onNodeWithTag("tab-close-all-private").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-dialog").assertExists()
        compose.onNodeWithTag("confirm-cancel").performClick()
        compose.waitForIdle()
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        compose.onNodeWithTag("tab-menu").performClick()
        compose.onNodeWithTag("tab-close-all-private").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-action").performClick()
        compose.waitForIdle()
        val remaining = vm.browserController.tabs.value.tabs
        assertEquals(1, remaining.size)
        assertFalse(remaining.any { it.isPrivate })
    }

    @Test fun newTabHomeShowsMinimalSearch2x4TilesAndRecentList() {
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
        compose.onNodeWithTag("new-tab-content").assertExists()
        compose.onNodeWithTag("home-search-input").assertExists()
        compose.onNodeWithTag("home-search-go").assertExists()
        compose.onNodeWithTag("txt-open-button").assertExists()
        // Grid 2x4: hanya 7 bookmark teratas + "Buka .txt".
        repeat(7) { index -> compose.onNodeWithTag("home-bookmark-$index").assertExists() }
        compose.onNodeWithTag("home-bookmark-7").assertDoesNotExist()
        repeat(5) { index -> compose.onNodeWithTag("home-history-$index").assertExists() }
        compose.onNodeWithText("Lanjutkan / Terbaru").assertExists()

        compose.onNodeWithTag("home-quick-history").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Riwayat 4").onFirst().assertExists()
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
