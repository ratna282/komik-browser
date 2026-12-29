package com.rafiramadhan.komikbrowser.search

data class SearchEngine(val id: String, val label: String, val template: String)

object SearchEngines {
    private val duckDuckGo = SearchEngine("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s")

    val all: List<SearchEngine> = listOf(
        SearchEngine("google", "Google", "https://www.google.com/search?q=%s"),
        duckDuckGo,
        SearchEngine("bing", "Bing", "https://www.bing.com/search?q=%s"),
        SearchEngine("brave", "Brave", "https://search.brave.com/search?q=%s"),
    )

    fun byId(id: String): SearchEngine = all.firstOrNull { it.id == id } ?: duckDuckGo
}
