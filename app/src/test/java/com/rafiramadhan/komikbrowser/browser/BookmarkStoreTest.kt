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
class BookmarkStoreTest {
    private val store = InMemoryKeyValueStore()
    private var now = 100L

    private fun newStore() = BookmarkStore(store) { now }

    @Test fun addListsNewestFirstAndDeduplicatesUrl() {
        val bookmarks = newStore()
        bookmarks.add("https://a.test", "A")
        now = 200L
        bookmarks.add("https://b.test", "  ")
        now = 300L
        bookmarks.add("https://a.test", "A baru")

        val all = bookmarks.all()
        assertEquals(listOf("https://b.test", "https://a.test"), all.map { it.url })
        assertEquals(200L, all[0].createdAt)
        assertEquals("A", all[1].title)
        assertEquals(100L, all[1].createdAt)
        assertNull(bookmarks.add("javascript:alert(1)", "X"))
    }

    @Test fun toggleAddsThenRemoves() {
        val bookmarks = newStore()
        assertTrue(bookmarks.toggle("https://a.test", "A"))
        assertTrue(bookmarks.find("https://a.test") != null)
        assertFalse(bookmarks.toggle("https://a.test", "A"))
        assertNull(bookmarks.find("https://a.test"))
    }

    @Test fun removeAndPersistAcrossInstances() {
        val first = newStore()
        first.add("https://a.test", "A")
        first.add("https://b.test", "B")

        val second = newStore()
        assertEquals(2, second.all().size)
        second.remove("https://a.test")
        assertNull(newStore().find("https://a.test"))
        assertEquals("https://b.test", newStore().all().single().url)
    }

    @Test fun corruptStorageReturnsEmpty() {
        store.putString(BookmarkStore.KEY, "{rusak")
        assertTrue(newStore().all().isEmpty())
    }
}
