package com.rafiramadhan.komikbrowser.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController
import com.rafiramadhan.komikbrowser.adblock.AdblockException
import com.rafiramadhan.komikbrowser.adblock.DnsAdblockStorage
import com.rafiramadhan.komikbrowser.adblock.DohDnsResolver
import com.rafiramadhan.komikbrowser.browser.Bookmark
import com.rafiramadhan.komikbrowser.browser.BookmarkStore
import com.rafiramadhan.komikbrowser.browser.BrowserController
import com.rafiramadhan.komikbrowser.browser.LocalTextHtml
import com.rafiramadhan.komikbrowser.browser.TxtFileException
import com.rafiramadhan.komikbrowser.browser.TxtFileReader
import com.rafiramadhan.komikbrowser.browser.DownloadEntry
import com.rafiramadhan.komikbrowser.browser.DownloadStore
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.browser.HistoryStore
import com.rafiramadhan.komikbrowser.browser.TabManager
import com.rafiramadhan.komikbrowser.browser.TabStateCodec
import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import com.rafiramadhan.komikbrowser.proxy.ProxyStore
import com.rafiramadhan.komikbrowser.proxy.ProxyTester
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import com.rafiramadhan.komikbrowser.translator.AiClient
import com.rafiramadhan.komikbrowser.translator.AiGateway
import com.rafiramadhan.komikbrowser.translator.PageImageLoader
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.TranslationCache
import com.rafiramadhan.komikbrowser.translator.ProtectedSocketFactory
import com.rafiramadhan.komikbrowser.translator.TranslatorController
import com.rafiramadhan.komikbrowser.vpn.BrowserVpnService
import com.rafiramadhan.komikbrowser.vpn.VpnManager
import com.rafiramadhan.komikbrowser.vpn.VpnResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class AppViewModel(
    val store: KeyValueStore,
    val appContext: Context? = null,
) : ViewModel() {
    val settingsStore = AppSettingsStore(store)
    var settings by mutableStateOf(settingsStore.load())
        private set
    val tabManager = TabManager()
    val historyStore = HistoryStore(store)
    val downloadStore = DownloadStore(store)
    val bookmarkStore = BookmarkStore(store)
    val proxyStore = ProxyStore(store)
    val proxyTester = ProxyTester()
    val proxies = mutableStateListOf<ProxyConfig>().apply { addAll(proxyStore.all()) }
    val browserController = BrowserController(tabManager, historyStore, downloadStore)
    val history = mutableStateListOf<HistoryEntry>()
    val downloads = mutableStateListOf<DownloadEntry>()
    val bookmarks = mutableStateListOf<Bookmark>()
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .socketFactory(
            ProtectedSocketFactory { socket ->
                BrowserVpnService.activeService?.protect(socket) ?: false
            },
        )
        .build()
    val aiClient: AiGateway = AiClient(httpClient)
    val translatorController = TranslatorController(viewModelScope, settingsStore, aiClient)
    val dnsAdblockController = AdblockDnsController(
        scope = viewModelScope,
        storage = DnsAdblockStorage(store),
        resolver = DohDnsResolver(httpClient),
        aiBaseUrlProvider = { settingsStore.load().ai.baseUrl },
        fetchList = { url -> fetchFilterList(url) },
    )
    val pageImageLoader = PageImageLoader(httpClient) { host -> dnsAdblockController.isHostBlocked(host) }
    val pageTranslatorController = PageTranslationController(
        viewModelScope,
        settingsStore,
        aiClient,
        pageImageLoader,
    )
    val vpnManager: VpnManager? = appContext?.let { VpnManager(it) }

    fun start() {
        val saved = TabStateCodec.decode(store.getString(TABS_V2_KEY))
        if (saved.isNotEmpty()) {
            browserController.startSaved(saved)
        } else {
            browserController.start(restoredTabs())
        }
        refreshHistory()
        refreshDownloads()
        refreshBookmarks()
    }

    fun updateSettings(next: BrowserSettings) {
        settings = next
        settingsStore.save(next)
    }

    fun syncVpn(): VpnResolution? = vpnManager?.sync(settings, proxyStore.all())

    fun onVpnConsentResult(granted: Boolean) {
        vpnManager?.onConsentResult(granted)
    }

    fun refreshProxies() {
        proxies.clear()
        proxies.addAll(proxyStore.all())
    }

    fun setProxyEnabled(enabled: Boolean) {
        updateSettings(settings.copy(proxyEnabled = enabled))
    }

    fun setActiveProxy(id: String?) {
        updateSettings(settings.copy(activeProxyId = id))
    }

    fun saveProxy(proxy: ProxyConfig) {
        proxyStore.save(proxy)
        refreshProxies()
    }

    fun deleteProxy(id: String) {
        proxyStore.remove(id)
        refreshProxies()
        if (settings.activeProxyId == id) {
            updateSettings(settings.copy(activeProxyId = null, proxyEnabled = false))
        }
    }

    private suspend fun fetchFilterList(url: String): String = withContext(Dispatchers.IO) {
        val request = runCatching { Request.Builder().url(url).get().build() }.getOrNull()
            ?: throw AdblockException("URL daftar filter tidak valid.")
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw AdblockException("Gagal mengambil daftar filter: HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            if (body.length > MAX_FILTER_LIST_CHARS) throw AdblockException("Daftar filter terlalu besar.")
            body
        }
    }

    fun refreshHistory() {
        history.clear()
        history.addAll(historyStore.all())
    }

    fun refreshDownloads() {
        downloads.clear()
        downloads.addAll(downloadStore.all())
    }

    fun refreshBookmarks() {
        bookmarks.clear()
        bookmarks.addAll(bookmarkStore.all())
    }

    fun toggleBookmark(url: String, title: String) {
        bookmarkStore.toggle(url, title)
        refreshBookmarks()
    }

    fun removeBookmark(url: String) {
        bookmarkStore.remove(url)
        refreshBookmarks()
    }

    fun openLocalTextTab(uriString: String): String? {
        val ctx = appContext ?: return null
        return try {
            val file = TxtFileReader.read(ctx, uriString)
            openLocalText(file.title, file.text)
        } catch (e: TxtFileException) {
            null
        }
    }

    fun openLocalText(title: String, text: String): String {
        val tabId = browserController.openTab()
        browserController.loadLocalContent(
            tabId = tabId,
            title = title,
            url = LocalTextHtml.localTabUrl(tabId),
            html = LocalTextHtml.readerHtml(text),
        )
        refreshHistory()
        refreshDownloads()
        refreshBookmarks()
        return tabId
    }

    fun onAppBackground() {
        val restorable = tabManager.restorableNormalTabs()
        store.putString(TABS_KEY, TabStateCodec.encodeUrls(restorable))
        store.putString(TABS_V2_KEY, TabStateCodec.encode(restorable))
    }

    fun restoredTabs(): List<String> = TabStateCodec.decodeUrls(store.getString(TABS_KEY))

    companion object {
        const val TABS_KEY = "tabs_v1"
        const val TABS_V2_KEY = "tabs_v2"
        const val MAX_FILTER_LIST_CHARS = 5 * 1024 * 1024
    }
}
