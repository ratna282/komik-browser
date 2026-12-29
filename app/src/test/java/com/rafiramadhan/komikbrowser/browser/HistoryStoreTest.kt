package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryStoreTest {
    private var now = 1_000L
    private val kv = InMemoryKeyValueStore()
    private fun newStore() = HistoryStore(kv) { now }

    @Test fun privateAddIsNoOp() {
        newStore().add("https://a.test", "A", isPrivate = true)

        assertTrue(newStore().all().isEmpty())
        assertNull(kv.getString("history_v1"))
    }

    @Test fun nonHttpAddIsNoOp() {
        val store = newStore()
        store.add("about:blank", "Blank", isPrivate = false)
        store.add("javascript:alert(1)", "Js", isPrivate = false)
        store.add("file:///etc/passwd", "File", isPrivate = false)

        assertTrue(store.all().isEmpty())
        assertNull(kv.getString("history_v1"))
    }

    @Test fun normalAddStoresNewestFirst() {
        val store = newStore()
        now = 1_000L
        store.add("https://a.test", "A", isPrivate = false)
        now = 2_000L
        store.add("https://b.test", "B", isPrivate = false)

        assertEquals(
            listOf(
                HistoryEntry("https://b.test", "B", 2_000L),
                HistoryEntry("https://a.test", "A", 1_000L),
            ),
            store.all(),
        )
    }

    @Test fun duplicateUrlOverwritesOldEntry() {
        val store = newStore()
        now = 1_000L
        store.add("https://a.test", "Lama", isPrivate = false)
        now = 2_000L
        store.add("https://b.test", "B", isPrivate = false)
        now = 3_000L
        store.add("https://a.test", "Baru", isPrivate = false)

        assertEquals(
            listOf(
                HistoryEntry("https://a.test", "Baru", 3_000L),
                HistoryEntry("https://b.test", "B", 2_000L),
            ),
            store.all(),
        )
    }

    @Test fun capsAt500KeepingNewest() {
        val store = newStore()
        for (i in 1..505) {
            now = i.toLong()
            store.add("https://x.test/$i", "Judul $i", isPrivate = false)
        }

        val all = store.all()
        assertEquals(500, all.size)
        assertEquals("https://x.test/505", all.first().url)
        assertEquals("https://x.test/6", all.last().url)
    }

    @Test fun persistsAcrossInstances() {
        now = 5_000L
        newStore().add("https://a.test", "A", isPrivate = false)

        assertEquals(listOf(HistoryEntry("https://a.test", "A", 5_000L)), newStore().all())
        assertTrue(kv.getString("history_v1")!!.trim().startsWith("["))
    }

    @Test fun removeDeletesEntryByUrl() {
        val store = newStore()
        now = 1_000L
        store.add("https://a.test", "A", isPrivate = false)
        now = 2_000L
        store.add("https://b.test", "B", isPrivate = false)

        store.remove(HistoryEntry("https://a.test", "A", 1_000L))
        assertEquals(listOf(HistoryEntry("https://b.test", "B", 2_000L)), store.all())

        store.remove(HistoryEntry("https://tidak-ada.test", "X", 1L))
        assertEquals(listOf(HistoryEntry("https://b.test", "B", 2_000L)), store.all())
    }

    @Test fun clearEmptiesHistory() {
        val store = newStore()
        store.add("https://a.test", "A", isPrivate = false)
        store.add("https://b.test", "B", isPrivate = false)

        store.clear()

        assertTrue(store.all().isEmpty())
        assertTrue(newStore().all().isEmpty())
    }

    @Test fun corruptJsonReadsAsEmptyAndCanRecover() {
        kv.putString("history_v1", "{rusak")
        val store = newStore()
        assertTrue(store.all().isEmpty())

        kv.putString("history_v1", "bukan array")
        assertTrue(store.all().isEmpty())

        now = 7_000L
        store.add("https://a.test", "A", isPrivate = false)
        assertEquals(listOf(HistoryEntry("https://a.test", "A", 7_000L)), store.all())
    }
}
