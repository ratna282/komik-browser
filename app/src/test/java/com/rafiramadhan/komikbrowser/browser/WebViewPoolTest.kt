package com.rafiramadhan.komikbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebViewPoolTest {
    @Test fun evictsLeastRecentlyUsedBeyondCapacity() {
        val evicted = mutableListOf<String>()
        val pool = WebViewPool<String>(maxSize = 2) { id, _ -> evicted += id }
        pool.put("a", "A")
        pool.put("b", "B")
        pool.touch("a")
        pool.put("c", "C")

        assertEquals(listOf("b"), evicted)
        assertEquals(listOf("a", "c"), pool.ids())
        assertNull(pool.get("b"))
        assertEquals("A", pool.get("a"))
    }

    @Test fun putExistingReplacesWithoutGrowing() {
        val evicted = mutableListOf<String>()
        val pool = WebViewPool<String>(maxSize = 2) { id, _ -> evicted += id }
        pool.put("a", "A1")
        pool.put("a", "A2")

        assertEquals(1, pool.size)
        assertEquals("A2", pool.get("a"))
        assertEquals(emptyList<String>(), evicted)
    }

    @Test fun removeAndContainsAndClear() {
        val pool = WebViewPool<String>(maxSize = 1)
        pool.put("a", "A")
        pool.contains("a").let { assertEquals(true, it) }
        assertEquals("A", pool.remove("a"))
        assertNull(pool.get("a"))
        pool.put("b", "B")
        pool.clear()
        assertEquals(0, pool.size)
    }
}
