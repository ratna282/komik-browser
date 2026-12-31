package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DnsCacheStoreTest {
    private val store = InMemoryKeyValueStore()
    private var now = 1_000L

    private fun newStore(maxEntries: Int = DnsCacheStore.MAX_ENTRIES) =
        DnsCacheStore(store, clockMs = { now }, maxEntries = maxEntries)

    private fun allowed(vararg ips: String) = DohLookup(false, ips.toList(), 60)
    private fun blocked() = DohLookup(true, emptyList(), 60)

    @Test fun persistsAcrossInstancesWithinTtl() {
        val first = newStore()
        first.put("a.test", allowed("1.2.3.4"), "https://dns.test/q", now + 60_000)
        first.put("ad.test", blocked(), "https://dns.test/q", now + 60_000)

        now += 30_000
        val second = newStore()
        assertEquals(listOf("1.2.3.4"), second.get("a.test")?.addresses)
        assertEquals(true, second.get("ad.test")?.blocked)
        assertEquals(2, second.size())

        now += 31_000
        assertNull(second.get("a.test"))
        assertNull(second.get("ad.test"))
    }

    @Test fun evictsAllowedEntriesBeforeBlockedWhenFull() {
        val cache = newStore(maxEntries = 2)
        cache.put("blocked.test", blocked(), "https://dns.test/q", now + 60_000)
        cache.put("allowed1.test", allowed("1.1.1.1"), "https://dns.test/q", now + 60_000)
        now += 5
        cache.put("allowed2.test", allowed("2.2.2.2"), "https://dns.test/q", now + 60_000)

        assertEquals(2, cache.size())
        assertEquals(true, cache.get("blocked.test")?.blocked)
        assertEquals(listOf("2.2.2.2"), cache.get("allowed2.test")?.addresses)
        assertNull(cache.get("allowed1.test"))
    }

    @Test fun clearEmptiesPersistedCache() {
        val cache = newStore()
        cache.put("a.test", allowed("1.2.3.4"), "https://dns.test/q", now + 60_000)
        cache.clear()
        assertEquals(0, cache.size())
        assertNull(newStore().get("a.test"))
    }

    @Test fun dohUrlChangeClearsCache() {
        val cache = newStore()
        cache.put("a.test", allowed("1.2.3.4"), "https://dns.one/q", now + 60_000)
        cache.onDohUrlChanged("https://dns.two/q")
        assertNull(cache.get("a.test"))
        assertNull(newStore().get("a.test"))
    }

    @Test fun corruptOrEmptyPersistedDataDoesNotCrash() {
        store.putString(DnsCacheStore.KEY, "{rusak")
        val cache = newStore()
        assertEquals(0, cache.size())
        assertNull(cache.get("a.test"))

        store.putString(DnsCacheStore.KEY, "{}")
        assertEquals(0, newStore().size())
    }
}
