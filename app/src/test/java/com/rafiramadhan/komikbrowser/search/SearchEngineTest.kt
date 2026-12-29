package com.rafiramadhan.komikbrowser.search

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchEngineTest {
    @Test fun hasFourEnginesWithExpectedTemplates() {
        assertEquals(4, SearchEngines.all.size)
        assertEquals(listOf("google", "duckduckgo", "bing", "brave"), SearchEngines.all.map { it.id })
        assertEquals("https://www.google.com/search?q=%s", SearchEngines.byId("google").template)
        assertEquals("https://duckduckgo.com/?q=%s", SearchEngines.byId("duckduckgo").template)
        assertEquals("https://www.bing.com/search?q=%s", SearchEngines.byId("bing").template)
        assertEquals("https://search.brave.com/search?q=%s", SearchEngines.byId("brave").template)
    }

    @Test fun byIdReturnsMatchingEngine() {
        assertEquals("Bing", SearchEngines.byId("bing").label)
    }

    @Test fun unknownIdFallsBackToDuckDuckGo() {
        assertEquals(SearchEngines.byId("duckduckgo"), SearchEngines.byId("tidak-ada"))
    }
}
