package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranslationCacheTest {
    private val block = TranslationBlock(BlockRect(1f, 2f, 3f, 4f), "Halo", "Hello")

    @Test fun textKeyDependsOnBlockLanguageAndStyle() {
        val cache = TranslationCache()
        val base = cache.textKey("Halo", "id", "formal")
        assertEquals(base, cache.textKey("Halo", "ID", " formal "))
        assertNotEquals(base, cache.textKey("Halo", "en", "formal"))
        assertNotEquals(base, cache.textKey("Halo", "id", "santai"))
        assertNotEquals(base, cache.textKey("Hai", "id", "formal"))
    }

    @Test fun memoryLruEvictsLeastRecentlyUsed() {
        val cache = TranslationCache(maxMemory = 2)
        cache.putText("a", "A")
        cache.putText("b", "B")
        assertEquals("A", cache.getText("a"))
        cache.putText("c", "C")
        assertEquals("A", cache.getText("a"))
        assertNull(cache.getText("b"))
        assertEquals("C", cache.getText("c"))
    }

    @Test fun persistsTextAcrossInstancesUpToMaxPersist() {
        val store = InMemoryKeyValueStore()
        val first = TranslationCache(store, maxPersist = 2)
        first.putText("k1", "v1")
        first.putText("k2", "v2")
        first.putText("k3", "v3")

        val second = TranslationCache(store, maxPersist = 2)
        assertNull(second.getText("k1"))
        assertEquals("v2", second.getText("k2"))
        assertEquals("v3", second.getText("k3"))
    }

    @Test fun imageKeyHashesBytesAndImageBlocksRoundTrip() {
        val cache = TranslationCache()
        assertEquals(cache.imageKey(byteArrayOf(1, 2, 3)), cache.imageKey(byteArrayOf(1, 2, 3)))
        assertNotEquals(cache.imageKey(byteArrayOf(1, 2, 3)), cache.imageKey(byteArrayOf(1, 2, 4)))

        val key = cache.imageKey(byteArrayOf(1, 2, 3))
        assertNull(cache.getImage(key))
        cache.putImage(key, listOf(block))
        assertEquals(listOf(block), cache.getImage(key))
    }

    @Test fun persistsImageAcrossInstances() {
        val store = InMemoryKeyValueStore()
        val first = TranslationCache(store)
        val key = first.imageKey(byteArrayOf(9, 9))
        first.putImage(key, listOf(block))

        val second = TranslationCache(store)
        val restored = second.getImage(key)
        assertNotNull(restored)
        assertEquals(listOf(block), restored)
    }

    @Test fun clearRemovesMemoryAndStorageAndCorruptDataIgnored() {
        val store = InMemoryKeyValueStore()
        val cache = TranslationCache(store)
        cache.putText("k", "v")
        assertNotNull(cache.getText("k"))
        cache.clear()
        assertNull(cache.getText("k"))

        store.putString(TranslationCache.KEY, "{rusak")
        val corrupted = TranslationCache(store)
        assertNull(corrupted.getText("k"))
    }
}
