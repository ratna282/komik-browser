package com.rafiramadhan.komikbrowser.browser

data class BrowserTab(
    val id: String,
    val url: String? = null,
    val title: String = "Tab baru",
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
)

data class TabState(
    val tabs: List<BrowserTab>,
    val activeTabId: String?,
) {
    val activeTab: BrowserTab? get() = tabs.firstOrNull { it.id == activeTabId }
}
