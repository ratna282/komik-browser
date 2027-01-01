package com.rafiramadhan.komikbrowser.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafiramadhan.komikbrowser.BuildConfig
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController
import com.rafiramadhan.komikbrowser.adblock.DnsAdblockStorage
import com.rafiramadhan.komikbrowser.adblock.DnsCacheStore
import com.rafiramadhan.komikbrowser.adblock.DohDnsResolver
import com.rafiramadhan.komikbrowser.adblock.FilterListUpdater
import com.rafiramadhan.komikbrowser.adblock.FilterUpdateReport
import com.rafiramadhan.komikbrowser.adblock.InternalDnsFetchClient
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
import com.rafiramadhan.komikbrowser.browser.WebViewPool
import android.webkit.WebView
import com.rafiramadhan.komikbrowser.proxy.AndroidWebViewProxySink
import com.rafiramadhan.komikbrowser.proxy.BrowserProxyController
import com.rafiramadhan.komikbrowser.proxy.ProxySettings
import com.rafiramadhan.komikbrowser.proxy.ProxyStorage
import com.rafiramadhan.komikbrowser.proxy.isWebViewProxyOverrideSupported
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import com.rafiramadhan.komikbrowser.translator.AiClient
import com.rafiramadhan.komikbrowser.translator.AiGateway
import com.rafiramadhan.komikbrowser.translator.PageImageLoader
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.TranslationCache
import com.rafiramadhan.komikbrowser.translator.TranslationSessionManager
import com.rafiramadhan.komikbrowser.translator.TranslatorController
import com.rafiramadhan.komikbrowser.update.AndroidUpdateInstaller
import com.rafiramadhan.komikbrowser.update.UnavailableUpdateInstaller
import com.rafiramadhan.komikbrowser.update.UpdateController
import com.rafiramadhan.komikbrowser.update.UpdateInstaller
import com.rafiramadhan.komikbrowser.update.UpdateRepository
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

class AppViewModel(
    val store: KeyValueStore,
    val appContext: Context? = null,
    aiGateway: AiGateway? = null,
    imageLoader: PageImageLoader? = null,
    private val webViewFactory: ((Context) -> WebView)? = null,
    updateInstaller: UpdateInstaller? = null,
    updateApiBaseUrl: String = UpdateRepository.DEFAULT_API_BASE_URL,
) : ViewModel() {
    val settingsStore = AppSettingsStore(store)
    var settings by mutableStateOf(settingsStore.load())
        private set

    val dnsAdblockStorage = DnsAdblockStorage(store)
    val proxyStorage = ProxyStorage(store)
    var proxySettings by mutableStateOf(proxyStorage.load())
        private set
    val proxyController = BrowserProxyController(
        sink = AndroidWebViewProxySink(),
        supportsWebViewOverride = { isWebViewProxyOverrideSupported() },
        aiHostProvider = { runCatching { java.net.URI(settingsStore.load().ai.baseUrl).host }.getOrNull() },
        dohHostProvider = { runCatching { java.net.URI(dnsAdblockStorage.loadConfig().dohUrl).host }.getOrNull() },
    )
    val proxyWebViewSupported: Boolean get() = proxyController.webViewSupported()

    init {
        viewModelScope.launch {
            settingsStore.state.collect { settings = it }
        }
        dnsAdblockStorage.migrateLegacyBrowserSettings(settings.dohUrl, settings.adblockEnabled)
        proxyController.apply(proxySettings)
    }

    val tabManager = TabManager()
    val historyStore = HistoryStore(store)
    val downloadStore = DownloadStore(store)
    val bookmarkStore = BookmarkStore(store)
    val browserController = BrowserController(tabManager, historyStore, downloadStore)
    val history = mutableStateListOf<HistoryEntry>()
    val downloads = mutableStateListOf<DownloadEntry>()
    val bookmarks = mutableStateListOf<Bookmark>()
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(proxyController.proxySelector())
        .build()
    val aiClient: AiGateway = aiGateway ?: AiClient(httpClient)
    val translatorController = TranslatorController(viewModelScope, settingsStore, aiClient)
    val dnsCacheStore = DnsCacheStore(store)
    val dohDnsResolver = DohDnsResolver(httpClient, cacheStore = dnsCacheStore)
    val dnsAdblockController = AdblockDnsController(
        scope = viewModelScope,
        storage = dnsAdblockStorage,
        resolver = dohDnsResolver,
        aiBaseUrlProvider = { settingsStore.load().ai.baseUrl },
        proxyHostProvider = { if (proxySettings.enabled) proxySettings.host else "" },
    )
    val filterListUpdater = FilterListUpdater(httpClient, store)
    val internalDnsFetchClient = InternalDnsFetchClient(
        resolver = dohDnsResolver,
        httpClient = httpClient,
        strictModeProvider = { dnsAdblockController.state.value.config.strictMode },
        proxyActiveProvider = { proxySettings.enabled },
        cookieSink = { url, cookie ->
            if (appContext != null) {
                runCatching {
                    CookieManager.getInstance().setCookie(url, cookie)
                    CookieManager.getInstance().flush()
                }
            }
        },
    )
    val pageImageLoader: PageImageLoader = imageLoader ?: PageImageLoader(
        httpClient = httpClient,
        urlBlocker = { url -> dnsAdblockController.isRequestBlocked(url) },
        hostBlocker = { host -> dnsAdblockController.isHostBlocked(host) },
    )
    val translationCache = TranslationCache(store)
    val translationSessions = TranslationSessionManager(viewModelScope) { tabId ->
        PageTranslationController(
            scope = viewModelScope,
            settingsStore = settingsStore,
            gateway = aiClient,
            imageLoader = pageImageLoader,
            cache = translationCache,
        )
    }
    val pageTranslatorController: PageTranslationController
        get() = translationSessions.sessionFor(null).controller

    /**
     * Pool WebView dimiliki ViewModel agar tidak ikut hancur saat route UI berubah.
     * Tab yang sedang menerjemahkan dilindungi dari eviction.
     */
    val webViewPool = WebViewPool<WebView>(
        maxSize = 3,
        onEvict = { _, view ->
            runCatching { (view.parent as? android.view.ViewGroup)?.removeView(view) }
            runCatching { view.destroy() }
        },
        protectedPredicate = { tabId -> translationSessions.isTranslating(tabId) },
    )

    /** WebView dibuat lewat ViewModel agar pool tetap hidup lintas route UI. */
    fun createWebView(context: Context): WebView = webViewFactory?.invoke(context) ?: WebView(context)

    val updateController = UpdateController(
        scope = viewModelScope,
        httpClient = httpClient,
        store = store,
        installer = updateInstaller ?: appContext?.let { AndroidUpdateInstaller(it) } ?: UnavailableUpdateInstaller(),
        downloadDir = appContext?.let { File(it.cacheDir, "updates") },
        currentVersionName = BuildConfig.VERSION_NAME,
        apiBaseUrl = updateApiBaseUrl,
        autoCheckEnabled = appContext != null,
    )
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
        val adblockConfig = dnsAdblockController.state.value.config
        if (adblockConfig.autoUpdateFilters && adblockConfig.filterUrls.isNotEmpty()) {
            viewModelScope.launch { updateFilterLists() }
        }
    }

    var filterUpdateMessage by mutableStateOf<String?>(null)
        private set

    suspend fun updateFilterLists(): FilterUpdateReport {
        val report = filterListUpdater.update(dnsAdblockController.state.value.config.filterUrls)
        dnsAdblockController.refreshFilterEngine()
        return report
    }

    fun refreshFilters() {
        viewModelScope.launch {
            val report = updateFilterLists()
            filterUpdateMessage = if (report.allOk) {
                "Filter diperbarui (${report.results.size} sumber)."
            } else {
                "Sebagian filter gagal diperbarui."
            }
        }
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        settings = settingsStore.update(transform)
    }

    fun updateSettings(next: BrowserSettings) {
        settings = settingsStore.update { next }
    }

    fun updateProxySettings(next: ProxySettings) {
        proxySettings = next
        proxyStorage.save(next)
        proxyController.apply(next)
    }

    override fun onCleared() {
        webViewPool.values().forEach { view ->
            runCatching { (view.parent as? android.view.ViewGroup)?.removeView(view) }
            runCatching { view.destroy() }
        }
        webViewPool.clear()
        translationSessions.closeAll()
        translationCache.flush()
        dnsAdblockController.close()
        proxyController.close()
        super.onCleared()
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

    fun updateBookmark(url: String, title: String) {
        bookmarkStore.update(url, title)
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
        translationCache.flush()
    }

    fun restoredTabs(): List<String> = TabStateCodec.decodeUrls(store.getString(TABS_KEY))

    companion object {
        const val TABS_KEY = "tabs_v1"
        const val TABS_V2_KEY = "tabs_v2"
    }
}

