package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class BrowserUiTest {
    @get:Rule val compose = createComposeRule()

    private fun launch(): Pair<InMemoryKeyValueStore, AppViewModel> {
        val store = InMemoryKeyValueStore()
        val vm = AppViewModel(store)
        compose.setContent { KomikBrowserTheme { KomikBrowserApp(viewModel = vm) } }
        return store to vm
    }

    private fun openMenuItem(tag: String) {
        compose.onNodeWithTag("menu-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun backFromRoute() {
        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
    }

    @Test fun addressBarSearchUsesDuckDuckGoAndShowsHome() {
        val (_, vm) = launch()

        compose.onNodeWithText("Komik Browser").assertExists()
        compose.onNodeWithTag("url-input").performTextInput("komik indo")
        compose.onNodeWithTag("url-input").performImeAction()
        compose.waitForIdle()

        assertEquals(
            "https://duckduckgo.com/?q=komik+indo",
            vm.browserController.tabs.value.activeTab!!.url,
        )
    }

    @Test fun homeSearchFieldNavigatesActiveTab() {
        val (_, vm) = launch()

        compose.onNodeWithTag("home-search-input").performTextInput("one piece")
        compose.onNodeWithTag("home-search-go").performClick()
        compose.waitForIdle()

        assertEquals(
            "https://duckduckgo.com/?q=one+piece",
            vm.browserController.tabs.value.activeTab!!.url,
        )
    }

    @Test fun changingSearchEngineToBingPersistsAndIsUsed() {
        val (store, vm) = launch()

        openMenuItem("menu-settings")
        compose.onNodeWithText("Mesin pencari").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Bing").performClick()
        compose.waitForIdle()

        assertEquals("bing", vm.settings.searchEngineId)
        assertEquals("bing", AppSettingsStore(store).load().searchEngineId)

        backFromRoute()
        compose.onNodeWithTag("url-input").performTextInput("komik indo")
        compose.onNodeWithTag("url-input").performImeAction()
        compose.waitForIdle()

        assertEquals(
            "https://www.bing.com/search?q=komik+indo",
            vm.browserController.tabs.value.activeTab!!.url,
        )
    }

    @Test fun privateTabIsNotRecordedInHistory() {
        val (_, vm) = launch()
        val normalId = vm.browserController.tabs.value.activeTabId!!

        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-menu").performClick()
        compose.onNodeWithTag("new-private-tab").performClick()
        compose.waitForIdle()

        val privateTab = vm.browserController.tabs.value.activeTab!!
        assertTrue(privateTab.isPrivate)
        assertNotEquals(normalId, privateTab.id)
        assertEquals(2, vm.browserController.tabs.value.tabs.size)

        openMenuItem("menu-history")
        compose.onNodeWithText("Belum ada riwayat.").assertExists()
        backFromRoute()

        compose.runOnIdle {
            vm.browserController.onPageFinished(normalId, "https://a.test/page", "Judul A")
            vm.browserController.onPageFinished(privateTab.id, "https://rahasia.test/page", "Rahasia")
        }
        openMenuItem("menu-settings")
        backFromRoute()
        openMenuItem("menu-history")

        compose.onNodeWithText("Judul A").assertExists()
        compose.onNodeWithText("Rahasia").assertDoesNotExist()
        assertEquals(listOf("https://a.test/page"), vm.historyStore.all().map { it.url })
    }

    @Test fun tabSwitcherOpensNewPrivateTab() {
        val (_, vm) = launch()

        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tab Samaran (0)").assertExists()
        compose.onNodeWithTag("tab-menu").performClick()
        compose.onNodeWithTag("new-private-tab").performClick()
        compose.waitForIdle()

        val state = vm.browserController.tabs.value
        assertEquals(2, state.tabs.size)
        assertTrue(state.activeTab!!.isPrivate)
    }

    @Test fun emptyHistoryAndDownloadsShowMessages() {
        launch()

        openMenuItem("menu-history")
        compose.onNodeWithText("Belum ada riwayat.").assertExists()
        backFromRoute()

        openMenuItem("menu-downloads")
        compose.onNodeWithText("Belum ada unduhan.").assertExists()
    }

    @Test fun historyScreenOpensEntryAndRemovesAndClears() {
        val (_, vm) = launch()
        compose.runOnIdle {
            vm.historyStore.add("https://a.test/page", "Judul A", isPrivate = false)
            vm.historyStore.add("https://b.test/page", "Judul B", isPrivate = false)
        }

        openMenuItem("menu-history")
        compose.onNodeWithTag("history-row-https://b.test/page").assertExists()
        compose.onNodeWithTag("history-row-https://a.test/page").assertExists()

        compose.onNodeWithContentDescription("Hapus Judul A").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("history-row-https://a.test/page").assertDoesNotExist()
        compose.onNodeWithTag("history-row-https://b.test/page").assertExists()

        compose.onNodeWithTag("history-row-https://b.test/page").performClick()
        compose.waitForIdle()
        assertEquals("https://b.test/page", vm.browserController.tabs.value.activeTab!!.url)
        assertFalse(vm.browserController.tabs.value.activeTab!!.isPrivate)

        openMenuItem("menu-history")
        compose.onNodeWithText("Bersihkan").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-dialog").assertExists()
        compose.onNodeWithTag("confirm-action").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Belum ada riwayat.").assertExists()
    }

    @Test fun downloadsScreenShowsRemovesAndClearsEntries() {
        val (_, vm) = launch()
        compose.runOnIdle {
            vm.downloadStore.add("https://x.test/files/komik.jpg", "komik.jpg", "Diunduh", isPrivate = false)
            vm.downloadStore.add("https://x.test/files/bab1.cbz", "bab1.cbz", "Diunduh", isPrivate = false)
        }

        openMenuItem("menu-downloads")
        compose.onNodeWithText("komik.jpg").assertExists()
        compose.onNodeWithText("bab1.cbz").assertExists()

        compose.onNodeWithContentDescription("Hapus komik.jpg").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("komik.jpg").assertDoesNotExist()
        compose.onNodeWithText("bab1.cbz").assertExists()

        compose.onNodeWithText("Bersihkan").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-dialog").assertExists()
        compose.onNodeWithTag("confirm-action").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Belum ada unduhan.").assertExists()
    }

    @Test fun closingTabChipRemovesTab() {
        val (_, vm) = launch()
        val normalId = vm.browserController.tabs.value.activeTabId!!
        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-menu").performClick()
        compose.onNodeWithTag("new-private-tab").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-segment-normal").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Tutup tab Tab baru")[0].performClick()
        compose.waitForIdle()

        val state = vm.browserController.tabs.value
        assertFalse(state.tabs.any { it.id == normalId })
        assertEquals(1, state.tabs.size)
        assertTrue(state.activeTab!!.isPrivate)
    }

    @Test fun overflowMenuOpensSettingsRouteAndBackReturns() {
        launch()

        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-translator").assertExists()
        compose.onNodeWithTag("menu-private-tab").assertExists()
        compose.onNodeWithTag("menu-settings").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("topbar-back").assertExists()
        compose.onNodeWithTag("url-input").assertDoesNotExist()

        compose.onNodeWithContentDescription("Kembali").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("url-input").assertExists()
    }

    @Test fun viewModelPersistsAndRestoresNormalTabsOnly() {
        val store = InMemoryKeyValueStore()
        val vm = AppViewModel(store)
        vm.browserController.start()
        vm.browserController.openTab("https://normal.test/page")
        vm.browserController.openTab("https://private.test/page", isPrivate = true)

        vm.onAppBackground()

        val saved = store.getString("tabs_v1")!!
        assertTrue(saved.contains("https://normal.test/page"))
        assertFalse(saved.contains("private.test"))
        val restored = AppViewModel(store).restoredTabs()
        assertEquals(listOf("https://normal.test/page"), restored)
    }

    @Test fun restoredTabsHandlesCorruptOrUnsafeValues() {
        val store = InMemoryKeyValueStore()
        store.putString("tabs_v1", "{rusak")
        assertTrue(AppViewModel(store).restoredTabs().isEmpty())

        store.putString("tabs_v1", """["https://ok.test","javascript:alert(1)","about:blank"]""")
        assertEquals(listOf("https://ok.test"), AppViewModel(store).restoredTabs())
    }
}
