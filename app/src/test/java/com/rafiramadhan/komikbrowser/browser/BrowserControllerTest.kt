package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserControllerTest {
    private val kv = InMemoryKeyValueStore()
    private var now = 1_000L
    private var seq = 0
    private lateinit var tabManager: TabManager
    private lateinit var historyStore: HistoryStore
    private lateinit var downloadStore: DownloadStore
    private lateinit var controller: BrowserController

    @Before fun setUp() {
        now = 1_000L
        seq = 0
        tabManager = TabManager { "t${++seq}" }
        historyStore = HistoryStore(kv) { now }
        downloadStore = DownloadStore(kv, { now }) { "d${++seq}" }
        controller = BrowserController(tabManager, historyStore, downloadStore)
    }

    @Test fun startCreatesSingleNormalTab() {
        controller.start()

        val state = controller.tabs.value
        assertEquals(1, state.tabs.size)
        assertEquals("t1", state.activeTabId)
        assertFalse(state.activeTab!!.isPrivate)
    }

    @Test fun startRestoresUrlsWhenGiven() {
        controller.start(listOf("https://a.test", "https://b.test"))

        val state = controller.tabs.value
        assertEquals(listOf("https://a.test", "https://b.test"), state.tabs.map { it.url })
        assertEquals("t2", state.activeTabId)
    }

    @Test fun openSelectCloseDelegateToTabManager() {
        controller.start()
        val id = controller.openTab("https://a.test")
        assertEquals(id, controller.tabs.value.activeTabId)

        controller.selectTab("t1")
        assertEquals("t1", controller.tabs.value.activeTabId)

        controller.closeTab(id)
        assertEquals(listOf("t1"), controller.tabs.value.tabs.map { it.id })
    }

    @Test fun onPageStartedMarksTabLoading() {
        controller.start()
        val id = controller.openTab("https://a.test")

        controller.onPageStarted(id, "https://a.test/next")

        val tab = controller.tabs.value.activeTab!!
        assertTrue(tab.isLoading)
        assertEquals("https://a.test/next", tab.url)
    }

    @Test fun onPageStartedUnknownTabIsIgnored() {
        controller.start()
        val before = controller.tabs.value

        controller.onPageStarted("tidak-ada", "https://a.test")

        assertEquals(before, controller.tabs.value)
    }

    @Test fun onPageFinishedNormalTabRecordsHistory() {
        controller.start()
        val id = controller.openTab("https://a.test")
        controller.onPageStarted(id, "https://a.test")
        now = 2_000L

        controller.onPageFinished(id, "https://a.test/page", "  Judul Halaman  ")

        val tab = controller.tabs.value.activeTab!!
        assertEquals("https://a.test/page", tab.url)
        assertEquals("Judul Halaman", tab.title)
        assertFalse(tab.isLoading)
        assertEquals(
            listOf(HistoryEntry("https://a.test/page", "Judul Halaman", 2_000L)),
            historyStore.all(),
        )
    }

    @Test fun onPageFinishedPrivateTabDoesNotRecordHistory() {
        controller.start()
        val id = controller.openTab("https://private.test", isPrivate = true)

        controller.onPageFinished(id, "https://private.test/page", "Rahasia")

        val tab = controller.tabs.value.activeTab!!
        assertEquals("Rahasia", tab.title)
        assertEquals("https://private.test/page", tab.url)
        assertFalse(tab.isLoading)
        assertTrue(historyStore.all().isEmpty())
        assertNull(kv.getString("history_v1"))
    }

    @Test fun onPageFinishedFallsBackToHostWhenTitleBlank() {
        controller.start()
        val id = controller.openTab("https://a.test")

        controller.onPageFinished(id, "https://a.test/x", null)
        assertEquals("a.test", controller.tabs.value.activeTab!!.title)

        controller.onPageFinished(id, "https://b.test/y", "   ")
        assertEquals("b.test", controller.tabs.value.activeTab!!.title)

        assertEquals(
            listOf(
                HistoryEntry("https://b.test/y", "b.test", 1_000L),
                HistoryEntry("https://a.test/x", "a.test", 1_000L),
            ),
            historyStore.all(),
        )
    }

    @Test fun updateNavigationStateUpdatesOnlyTargetTab() {
        controller.start()
        val id = controller.openTab("https://a.test")

        controller.updateNavigationState(id, canGoBack = true, canGoForward = true)

        val target = controller.tabs.value.tabs.first { it.id == id }
        assertTrue(target.canGoBack)
        assertTrue(target.canGoForward)
        val other = controller.tabs.value.tabs.first { it.id == "t1" }
        assertFalse(other.canGoBack)
        assertFalse(other.canGoForward)

        val before = controller.tabs.value
        controller.updateNavigationState("hantu", canGoBack = true, canGoForward = true)
        assertEquals(before, controller.tabs.value)
    }

    @Test fun onPageFinishedNonHttpUrlIsNotRecorded() {
        controller.start()
        val id = controller.openTab("about:blank")

        controller.onPageFinished(id, "about:blank", "Blank")

        assertEquals("Blank", controller.tabs.value.activeTab!!.title)
        assertTrue(historyStore.all().isEmpty())
    }

    @Test fun onDownloadRequestedPrivateTabReturnsNull() {
        controller.start()
        val id = controller.openTab("https://private.test", isPrivate = true)

        val result = controller.onDownloadRequested(id, "https://x.test/files/komik.jpg", null, "image/jpeg")

        assertNull(result)
        assertTrue(downloadStore.all().isEmpty())
        assertNull(kv.getString("downloads_v1"))
    }

    @Test fun onDownloadRequestedNormalTabRecordsEntry() {
        controller.start()
        val id = controller.openTab("https://x.test")
        now = 3_000L

        val result = controller.onDownloadRequested(id, "https://x.test/files/komik.jpg?x=1", null, "image/jpeg")
        val entry = result!!

        assertEquals(
            DownloadEntry(entry.id, "https://x.test/files/komik.jpg?x=1", "komik.jpg", "Diunduh", 3_000L),
            entry,
        )
        assertEquals(listOf(entry), downloadStore.all())
    }

    @Test fun onDownloadRequestedUsesContentDispositionFileName() {
        controller.start()
        val id = controller.openTab("https://x.test")

        val result = controller.onDownloadRequested(
            id,
            "https://x.test/unduh?id=7",
            "attachment; filename=\"bab1.cbz\"",
            "application/octet-stream",
        )

        assertEquals("bab1.cbz", result!!.fileName)
    }

    @Test fun onDownloadRequestedUnknownTabReturnsNull() {
        controller.start()

        assertNull(controller.onDownloadRequested("tidak-ada", "https://x.test/a.cbz", null, null))
        assertTrue(downloadStore.all().isEmpty())
    }

    @Test fun closeAllPrivateTabsKeepsNormalsAndReportsChange() {
        controller.start()
        val normal2 = controller.openTab("https://normal.test")
        controller.openTab("https://private1.test", isPrivate = true)
        controller.openTab("https://private2.test", isPrivate = true)

        assertTrue(controller.closeAllPrivateTabs())

        val state = controller.tabs.value
        assertEquals(listOf("t1", normal2), state.tabs.map { it.id })
        assertTrue(state.tabs.none { it.isPrivate })
        assertEquals(normal2, state.activeTabId)

        assertFalse(controller.closeAllPrivateTabs())
        assertEquals(2, controller.tabs.value.tabs.size)
    }

    @Test fun closeAllPrivateTabsWhenOnlyPrivateLeavesFreshNormalTab() {
        controller.start()
        controller.openTab("https://private.test", isPrivate = true)
        controller.closeTab("t1")
        assertTrue(controller.tabs.value.tabs.single().isPrivate)

        assertTrue(controller.closeAllPrivateTabs())

        val tab = controller.tabs.value.tabs.single()
        assertFalse(tab.isPrivate)
        assertNull(tab.url)
        assertEquals(tab.id, controller.tabs.value.activeTabId)
    }

    @Test fun restorableNormalUrlsExcludePrivateTabs() {
        controller.start()
        controller.openTab("https://normal.test")
        controller.openTab("https://private.test", isPrivate = true)
        controller.openTab("https://normal2.test", isPrivate = false)
        controller.openTab("https://private2.test", isPrivate = true)

        assertEquals(
            listOf("https://normal.test", "https://normal2.test"),
            tabManager.restorableNormalUrls(),
        )
    }
}
