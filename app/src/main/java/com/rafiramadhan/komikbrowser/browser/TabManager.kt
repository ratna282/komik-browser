package com.rafiramadhan.komikbrowser.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class TabManager(private val idFactory: () -> String = { UUID.randomUUID().toString() }) {
    private val _state = MutableStateFlow(TabState(emptyList(), null))
    val state: StateFlow<TabState> = _state.asStateFlow()

    fun start(restoredNormalUrls: List<String> = emptyList()): String {
        val current = _state.value
        if (current.tabs.isNotEmpty()) {
            return current.activeTabId ?: current.tabs.first().id
        }
        if (restoredNormalUrls.isEmpty()) return openTab()
        val tabs = restoredNormalUrls.map { url -> BrowserTab(id = idFactory(), url = url) }
        val active = tabs.last().id
        _state.value = TabState(tabs = tabs, activeTabId = active)
        return active
    }

    fun openTab(url: String? = null, isPrivate: Boolean = false): String {
        val tab = BrowserTab(id = idFactory(), url = url, isPrivate = isPrivate)
        val current = _state.value
        _state.value = current.copy(tabs = current.tabs + tab, activeTabId = tab.id)
        return tab.id
    }

    fun closeTab(id: String): String? {
        val current = _state.value
        val index = current.tabs.indexOfFirst { it.id == id }
        if (index < 0) return current.activeTabId

        val remaining = current.tabs.filterIndexed { i, _ -> i != index }
        if (remaining.isEmpty()) {
            val tab = BrowserTab(id = idFactory())
            _state.value = TabState(tabs = listOf(tab), activeTabId = tab.id)
            return tab.id
        }
        val nextActive = if (current.activeTabId == id) {
            remaining[minOf(index, remaining.lastIndex)].id
        } else {
            current.activeTabId
        }
        _state.value = TabState(tabs = remaining, activeTabId = nextActive)
        return nextActive
    }

    fun selectTab(id: String) {
        val current = _state.value
        if (current.tabs.none { it.id == id }) return
        _state.value = current.copy(activeTabId = id)
    }

    fun updateTab(id: String, transform: (BrowserTab) -> BrowserTab) {
        val current = _state.value
        if (current.tabs.none { it.id == id }) return
        _state.value = current.copy(
            tabs = current.tabs.map { if (it.id == id) transform(it) else it },
        )
    }

    fun restorableNormalUrls(): List<String> =
        _state.value.tabs
            .filter { !it.isPrivate && !it.url.isNullOrBlank() }
            .mapNotNull { it.url }
}
