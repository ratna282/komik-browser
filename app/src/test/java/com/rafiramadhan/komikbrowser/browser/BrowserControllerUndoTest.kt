package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserControllerUndoTest {
    private var seq = 0
    private fun controller(): BrowserController {
        seq = 0
        val kv = InMemoryKeyValueStore()
        return BrowserController(TabManager { "t${++seq}" }, HistoryStore(kv) { 1L }, DownloadStore(kv) { "d${++seq}" })
    }

    @Test fun undoRestoresClosedTabAtOriginalPosition() {
        val c = controller()
        c.start()
        c.openTab("https://a.test")
        c.openTab("https://b.test")
        c.closeTab("t2")

        assertTrue(c.undoCloseTab())
        assertEquals(listOf("t1", "t2", "t3"), c.tabs.value.tabs.map { it.id })
        assertEquals("https://a.test", c.tabs.value.activeTab!!.url)
        assertFalse(c.undoCloseTab())
    }

    @Test fun undoLastRemainingTabReplacesFreshPlaceholder() {
        val c = controller()
        c.start()
        c.openTab("https://a.test")
        c.closeTab("t1")
        c.closeTab("t2")
        assertEquals("t3", c.tabs.value.activeTabId)
        assertEquals(null, c.tabs.value.activeTab!!.url)

        assertTrue(c.undoCloseTab())
        assertEquals(listOf("t2"), c.tabs.value.tabs.map { it.id })
        assertEquals("https://a.test", c.tabs.value.activeTab!!.url)
        assertEquals("t2", c.tabs.value.activeTabId)
    }

    @Test fun undoWithoutClosedTabReturnsFalse() {
        val c = controller()
        c.start()
        assertFalse(c.undoCloseTab())
        assertNull(c.lastClosedTab)
    }

    @Test fun duplicateAndOpenFromOpenerKeepPrivacy() {
        val c = controller()
        c.start()
        val priv = c.openTab("https://p.test", isPrivate = true)

        val child = c.openFromOpener("https://child.test", priv)
        val tab = c.tabs.value.tabs.first { it.id == child }
        assertTrue(tab.isPrivate)
        assertEquals(priv, tab.openerTabId)

        val copy = c.duplicateTab(child)!!
        assertEquals("https://child.test", c.tabs.value.tabs.first { it.id == copy }.url)
    }

    @Test fun closePrivateTabKeepsUndoEntry() {
        val c = controller()
        c.start()
        val priv = c.openTab("https://p.test", isPrivate = true)
        c.closeTab(priv)
        assertTrue(c.undoCloseTab())
        assertEquals(listOf(priv), c.tabs.value.tabs.map { it.id })
    }
}
