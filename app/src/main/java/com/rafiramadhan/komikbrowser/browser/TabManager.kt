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
        return startSaved(restoredNormalUrls.map { SavedTab(url = it, title = "Tab baru", scrollY = 0) })
    }

    fun startSaved(saved: List<SavedTab>): String {
        val current = _state.value
        if (current.tabs.isNotEmpty()) {
            return current.activeTabId ?: current.tabs.first().id
        }
        if (saved.isEmpty()) return openTab()
        val tabs = saved.map { item ->
            BrowserTab(
                id = idFactory(),
                url = item.url,
                title = item.title.ifBlank { "Tab baru" },
                scrollY = item.scrollY.coerceAtLeast(0),
            )
        }
        _state.value = TabState(tabs = tabs, activeTabId = tabs.last().id)
        return tabs.last().id
    }

    fun openTab(url: String? = null, isPrivate: Boolean = false, openerTabId: String? = null): String {
        val tab = BrowserTab(id = idFactory(), url = url, isPrivate = isPrivate, openerTabId = openerTabId)
        val current = _state.value
        _state.value = current.copy(tabs = current.tabs + tab, activeTabId = tab.id)
        return tab.id
    }

    fun duplicateTab(id: String): String? {
        val current = _state.value
        val index = current.tabs.indexOfFirst { it.id == id }
        if (index < 0) return null
        val source = current.tabs[index]
        val copy = source.copy(
            id = idFactory(),
            isLoading = false,
            canGoBack = false,
            canGoForward = false,
            scrollY = 0,
        )
        val tabs = current.tabs.toMutableList().apply { add(index + 1, copy) }
        _state.value = TabState(tabs = tabs, activeTabId = copy.id)
        return copy.id
    }

    fun restoreTab(tab: BrowserTab, index: Int): String {
        val current = _state.value
        if (current.tabs.any { it.id == tab.id }) {
            selectTab(tab.id)
            return tab.id
        }
        val tabs = current.tabs.toMutableList()
        tabs.add(index.coerceIn(0, tabs.size), tab)
        _state.value = TabState(tabs = tabs, activeTabId = tab.id)
        return tab.id
    }

    fun replaceTabs(tabs: List<BrowserTab>, activeTabId: String?) {
        _state.value = TabState(
            tabs = tabs,
            activeTabId = activeTabId ?: tabs.lastOrNull()?.id,
        )
    }

    fun setScrollY(tabId: String, scrollY: Int) {
        updateTab(tabId) { it.copy(scrollY = scrollY.coerceAtLeast(0)) }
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

    fun restorableNormalTabs(): List<BrowserTab> =
        _state.value.tabs.filter { !it.isPrivate && !it.url.isNullOrBlank() && it.content == null }

    fun restorableNormalUrls(): List<String> = restorableNormalTabs().mapNotNull { it.url }
}
