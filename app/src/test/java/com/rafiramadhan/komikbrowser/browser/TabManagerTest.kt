package com.rafiramadhan.komikbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabManagerTest {
    private var seq = 0
    private fun newManager() = TabManager { "t${++seq}" }

    @Test fun startCreatesOneNormalActiveTab() {
        val tm = newManager()

        assertEquals("t1", tm.start())

        val state = tm.state.value
        assertEquals(1, state.tabs.size)
        assertEquals("t1", state.activeTabId)
        val tab = state.activeTab!!
        assertEquals("t1", tab.id)
        assertNull(tab.url)
        assertEquals("Tab baru", tab.title)
        assertFalse(tab.isPrivate)
        assertFalse(tab.isLoading)
        assertFalse(tab.canGoBack)
        assertFalse(tab.canGoForward)
    }

    @Test fun startRestoresNormalUrlsWithLastActive() {
        val tm = newManager()

        val active = tm.start(listOf("https://a.test", "https://b.test"))

        assertEquals("t2", active)
        assertEquals(
            listOf("t1" to "https://a.test", "t2" to "https://b.test"),
            tm.state.value.tabs.map { it.id to it.url },
        )
        assertTrue(tm.state.value.tabs.none { it.isPrivate })
        assertEquals("t2", tm.state.value.activeTabId)
        assertEquals(listOf("https://a.test", "https://b.test"), tm.restorableNormalUrls())
    }

    @Test fun startIsIdempotentWhenTabsAlreadyExist() {
        val tm = newManager()
        tm.start()

        assertEquals("t1", tm.start(listOf("https://a.test")))
        assertEquals(1, tm.state.value.tabs.size)
    }

    @Test fun openTabAppendsAndActivates() {
        val tm = newManager()
        tm.start()

        val normal = tm.openTab("https://a.test")
        assertEquals("t2", normal)
        assertEquals("t2", tm.state.value.activeTabId)

        val private = tm.openTab(isPrivate = true)
        assertEquals("t3", private)
        val tab = tm.state.value.activeTab!!
        assertTrue(tab.isPrivate)
        assertNull(tab.url)
        assertEquals("Tab baru", tab.title)
        assertEquals(listOf("t1", "t2", "t3"), tm.state.value.tabs.map { it.id })
    }

    @Test fun closeActiveTabSelectsNeighbor() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        tm.openTab("https://b.test")
        tm.selectTab("t2")

        assertEquals("t3", tm.closeTab("t2"))
        assertEquals(listOf("t1", "t3"), tm.state.value.tabs.map { it.id })
        assertEquals("t3", tm.state.value.activeTabId)

        assertEquals("t1", tm.closeTab("t3"))
        assertEquals("t1", tm.state.value.activeTabId)
    }

    @Test fun closeInactiveTabKeepsActiveTab() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        tm.openTab("https://b.test")

        assertEquals("t3", tm.closeTab("t1"))
        assertEquals("t3", tm.state.value.activeTabId)
        assertEquals(listOf("t2", "t3"), tm.state.value.tabs.map { it.id })
    }

    @Test fun closingOnlyTabOpensFreshNormalTab() {
        val tm = newManager()
        tm.start()

        assertEquals("t2", tm.closeTab("t1"))
        val tab = tm.state.value.tabs.single()
        assertEquals("t2", tab.id)
        assertFalse(tab.isPrivate)
        assertNull(tab.url)
        assertEquals("t2", tm.state.value.activeTabId)
    }

    @Test fun closingLastPrivateTabOpensFreshNormalTab() {
        val tm = newManager()
        tm.start()
        tm.openTab(isPrivate = true)
        tm.closeTab("t1")
        assertTrue(tm.state.value.tabs.single().isPrivate)

        assertEquals("t3", tm.closeTab("t2"))
        val tab = tm.state.value.tabs.single()
        assertEquals("t3", tab.id)
        assertFalse(tab.isPrivate)
        assertNull(tab.url)
    }

    @Test fun closeUnknownTabKeepsState() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        val before = tm.state.value

        assertEquals("t2", tm.closeTab("tidak-ada"))
        assertEquals(before, tm.state.value)
    }

    @Test fun selectTabOnlyChangesActiveWhenPresent() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")

        tm.selectTab("t1")
        assertEquals("t1", tm.state.value.activeTabId)

        tm.selectTab("hantu")
        assertEquals("t1", tm.state.value.activeTabId)
        assertEquals(2, tm.state.value.tabs.size)
    }

    @Test fun updateTabTransformsOnlyMatchingTab() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")

        tm.updateTab("t2") { it.copy(title = "Judul", isLoading = true, canGoBack = true) }

        val t2 = tm.state.value.tabs.first { it.id == "t2" }
        assertEquals("Judul", t2.title)
        assertTrue(t2.isLoading)
        assertTrue(t2.canGoBack)
        val t1 = tm.state.value.tabs.first { it.id == "t1" }
        assertEquals("Tab baru", t1.title)
        assertFalse(t1.isLoading)

        val before = tm.state.value
        tm.updateTab("hantu") { it.copy(title = "X") }
        assertEquals(before, tm.state.value)
    }

    @Test fun restorableNormalUrlsSkipsPrivateBlankAndMissing() {
        val tm = newManager()
        tm.start()
        tm.openTab("https://a.test")
        tm.openTab("https://private.test", isPrivate = true)
        tm.openTab("   ")
        tm.openTab(url = null, isPrivate = true)

        assertEquals(listOf("https://a.test"), tm.restorableNormalUrls())
    }
}
