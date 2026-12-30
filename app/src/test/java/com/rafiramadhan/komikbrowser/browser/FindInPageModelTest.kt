package com.rafiramadhan.komikbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FindInPageModelTest {
    @Test fun statusShowsNoResultOrCounter() {
        assertEquals("", FindInPageState(open = true, query = "").status)
        assertEquals("", FindInPageState(open = true, query = "x").status)
        assertEquals(
            FindInPageModel.NOT_FOUND,
            FindInPageState(open = true, query = "x", searched = true, total = 0).status,
        )
        assertEquals(
            "3/12",
            FindInPageState(open = true, query = "x", searched = true, current = 3, total = 12).status,
        )
    }

    @Test fun updateResultClampsOrdinal() {
        val searched = FindInPageModel.updateResult(FindInPageState(open = true, query = "x"), 0, 4)
        assertEquals(1, searched.current)
        assertEquals(4, searched.total)
        assertTrue(searched.searched)

        val none = FindInPageModel.updateResult(searched, 2, 0)
        assertEquals(0, none.current)
        assertEquals(0, none.total)

        val clamped = FindInPageModel.updateResult(searched, 9, 4)
        assertEquals(4, clamped.current)
    }

    @Test fun nextIndexWrapsBothDirections() {
        assertEquals(2, FindInPageModel.nextIndex(1, 3, forward = true))
        assertEquals(1, FindInPageModel.nextIndex(3, 3, forward = true))
        assertEquals(3, FindInPageModel.nextIndex(1, 3, forward = false))
        assertEquals(2, FindInPageModel.nextIndex(3, 3, forward = false))
        assertEquals(1, FindInPageModel.nextIndex(0, 3, forward = true))
        assertEquals(3, FindInPageModel.nextIndex(0, 3, forward = false))
        assertEquals(0, FindInPageModel.nextIndex(1, 0, forward = true))
    }

    @Test fun scriptsEscapeQueryAndUseDirection() {
        val next = FindInPageModel.findScript("a\"b", forward = true)
        assertTrue(next.contains("a\\\"b"))
        assertTrue(next.contains("window.find"))
        assertTrue(next.contains("false,true,false,true,false"))
        val prev = FindInPageModel.findScript("x", forward = false)
        assertTrue(prev.contains("true,true,false,true,false"))
    }
}
