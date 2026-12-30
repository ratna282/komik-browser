package com.rafiramadhan.komikbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabManagerMultiTabTest {
    private var seq = 0
    private fun newManager() = TabManager { "t${++seq}" }

    @Test fun openTabStoresOpenerId() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        val child = tm.openTab("https://b.test", openerTabId = "t2")
        assertEquals("t3", child)
        assertEquals("t2", tm.state.value.tabs.first { it.id == child }.openerTabId)
    }

    @Test fun duplicateTabCopiesUrlNextToSourceAndActivates() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        tm.openTab("https://b.test")
        tm.selectTab("t2")
        tm.setScrollY("t2", 400)

        val copyId = tm.duplicateTab("t2")

        assertEquals("t4", copyId)
        val state = tm.state.value
        assertEquals(listOf("t1", "t2", "t4", "t3"), state.tabs.map { it.id })
        val copy = state.tabs.first { it.id == "t4" }
        assertEquals("https://a.test", copy.url)
        assertEquals(0, copy.scrollY)
        assertEquals("t4", state.activeTabId)
        assertNull(tm.duplicateTab("hantu"))
    }

    @Test fun restoreTabInsertsAtOriginalIndexAndSelects() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        tm.openTab("https://b.test")
        val closed = tm.state.value.tabs.first { it.id == "t2" }
        tm.closeTab("t2")

        assertEquals("t2", tm.restoreTab(closed, 1))
        assertEquals(listOf("t1", "t2", "t3"), tm.state.value.tabs.map { it.id })
        assertEquals("t2", tm.state.value.activeTabId)
    }

    @Test fun restoreSavedTabsKeepsTitleAndScroll() {
        val tm = newManager()
        val active = tm.startSaved(
            listOf(
                SavedTab("https://a.test", "Judul A", 120),
                SavedTab("https://b.test", " ", 0),
            ),
        )
        assertEquals("t2", active)
        val tabs = tm.state.value.tabs
        assertEquals("Judul A", tabs[0].title)
        assertEquals(120, tabs[0].scrollY)
        assertEquals("Tab baru", tabs[1].title)
    }

    @Test fun restorableNormalTabsSkipsLocalContentTabs() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        val local = tm.openTab("txt://lokal/catatan.txt")
        tm.updateTab(local) { it.copy(content = "<pre>halo</pre>") }

        val restorable = tm.restorableNormalTabs()
        assertEquals(listOf("https://a.test"), restorable.map { it.url })
        assertTrue(tm.restorableNormalUrls().none { it.contains("txt://") })
    }

    @Test fun replaceTabsSwapsState() {
        val tm = newManager()
        tm.start()
        val replacement = BrowserTab(id = "x1", url = "https://x.test")
        tm.replaceTabs(listOf(replacement), "x1")
        assertEquals(listOf("x1"), tm.state.value.tabs.map { it.id })
        assertEquals("x1", tm.state.value.activeTabId)
    }
}
