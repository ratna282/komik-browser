package com.rafiramadhan.komikbrowser.browser

import kotlinx.coroutines.flow.StateFlow

class BrowserController(
    private val tabManager: TabManager,
    private val historyStore: HistoryStore,
    private val downloadStore: DownloadStore,
) {
    val tabs: StateFlow<TabState> = tabManager.state

    fun start(restoredNormalUrls: List<String> = emptyList()) {
        tabManager.start(restoredNormalUrls)
    }

    fun openTab(url: String? = null, isPrivate: Boolean = false): String =
        tabManager.openTab(url, isPrivate)

    fun closeTab(id: String) {
        tabManager.closeTab(id)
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
        tabManager.updateTab(tabId) { it.copy(url = url, isLoading = true) }
    }

    fun updateNavigationState(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        tabManager.updateTab(tabId) {
            it.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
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

    private companion object {
        const val STATUS_DOWNLOADED = "Diunduh"
    }
}
