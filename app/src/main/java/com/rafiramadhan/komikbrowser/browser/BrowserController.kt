package com.rafiramadhan.komikbrowser.browser

import kotlinx.coroutines.flow.StateFlow

data class ClosedTab(val tab: BrowserTab, val index: Int)

class BrowserController(
    private val tabManager: TabManager,
    private val historyStore: HistoryStore,
    private val downloadStore: DownloadStore,
) {
    val tabs: StateFlow<TabState> = tabManager.state

    var lastClosedTab: ClosedTab? = null
        private set

    fun start(restoredNormalUrls: List<String> = emptyList()) {
        tabManager.start(restoredNormalUrls)
    }

    fun startSaved(saved: List<SavedTab>) {
        tabManager.startSaved(saved)
    }

    fun openTab(url: String? = null, isPrivate: Boolean = false, openerTabId: String? = null): String =
        tabManager.openTab(url, isPrivate, openerTabId)

    fun openFromOpener(url: String, openerTabId: String?): String {
        val opener = tabs.value.tabs.firstOrNull { it.id == openerTabId }
        return tabManager.openTab(url = url, isPrivate = opener?.isPrivate ?: false, openerTabId = opener?.id)
    }

    fun duplicateTab(id: String): String? = tabManager.duplicateTab(id)

    fun closeTab(id: String) {
        val current = tabs.value
        val index = current.tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val closing = current.tabs[index]
        lastClosedTab = ClosedTab(closing, index)
        tabManager.closeTab(id)
    }

    fun undoCloseTab(): Boolean {
        val closed = lastClosedTab ?: return false
        val current = tabs.value
        if (current.tabs.any { it.id == closed.tab.id }) {
            lastClosedTab = null
            return false
        }
        val onlyPlaceholder = current.tabs.size == 1 &&
            current.tabs.single().url == null &&
            current.tabs.single().content == null &&
            current.tabs.single().id != closed.tab.id
        if (onlyPlaceholder) {
            tabManager.replaceTabs(listOf(closed.tab), closed.tab.id)
        } else {
            tabManager.restoreTab(closed.tab, closed.index)
        }
        lastClosedTab = null
        return true
    }

    fun selectTab(id: String) {
        tabManager.selectTab(id)
    }

    fun onPageStarted(tabId: String, url: String) {
        tabManager.updateTab(tabId) { it.copy(url = url, isLoading = true) }
    }

    fun onPageFinished(tabId: String, url: String, title: String?) {
        val tab = tabs.value.tabs.firstOrNull { it.id == tabId } ?: return
        val displayTitle = WebViewPolicy.historyLabel(url, title)
        tabManager.updateTab(tabId) {
            it.copy(url = url, title = displayTitle, isLoading = false)
        }
        if (url.startsWith("http")) {
            historyStore.add(url, displayTitle, tab.isPrivate)
        }
    }

    fun navigate(tabId: String, url: String) {
        tabManager.updateTab(tabId) { it.copy(url = url, isLoading = true, content = null) }
    }

    fun loadLocalContent(tabId: String, title: String, url: String, html: String) {
        tabManager.updateTab(tabId) {
            it.copy(url = url, title = title, content = html, isLoading = true)
        }
    }

    fun setScrollY(tabId: String, scrollY: Int) {
        tabManager.setScrollY(tabId, scrollY)
    }

    fun updateNavigationState(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        tabManager.updateTab(tabId) {
            it.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
    }

    fun setLoading(tabId: String, loading: Boolean) {
        tabManager.updateTab(tabId) { it.copy(isLoading = loading) }
    }

    fun onDownloadRequested(
        tabId: String,
        url: String,
        contentDisposition: String?,
        mimeType: String?,
    ): DownloadEntry? {
        val tab = tabs.value.tabs.firstOrNull { it.id == tabId } ?: return null
        val fileName = DownloadFileName.from(url, contentDisposition, mimeType)
        return downloadStore.add(url, fileName, STATUS_DOWNLOADED, tab.isPrivate)
    }

    fun closeAllPrivateTabs(): Boolean {
        val privateIds = tabs.value.tabs.filter { it.isPrivate }.map { it.id }
        if (privateIds.isEmpty()) return false
        privateIds.forEach { tabManager.closeTab(it) }
        return true
    }

    fun restorableTabs(): List<BrowserTab> = tabManager.restorableNormalTabs()

    private companion object {
        const val STATUS_DOWNLOADED = "Diunduh"
    }
}
