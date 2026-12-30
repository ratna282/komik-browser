package com.rafiramadhan.komikbrowser.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafiramadhan.komikbrowser.browser.BrowserController
import com.rafiramadhan.komikbrowser.browser.DownloadEntry
import com.rafiramadhan.komikbrowser.browser.DownloadStore
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.browser.HistoryStore
import com.rafiramadhan.komikbrowser.browser.TabManager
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
import com.rafiramadhan.komikbrowser.translator.ProtectedSocketFactory
import com.rafiramadhan.komikbrowser.translator.TranslatorController
import com.rafiramadhan.komikbrowser.vpn.BrowserVpnService
import com.rafiramadhan.komikbrowser.vpn.VpnManager
import com.rafiramadhan.komikbrowser.vpn.VpnResolution
import okhttp3.OkHttpClient
import org.json.JSONArray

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
    val proxyStore = ProxyStore(store)
    val proxyTester = ProxyTester()
    val proxies = mutableStateListOf<ProxyConfig>().apply { addAll(proxyStore.all()) }
    val browserController = BrowserController(tabManager, historyStore, downloadStore)
    val history = mutableStateListOf<HistoryEntry>()
    val downloads = mutableStateListOf<DownloadEntry>()
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .socketFactory(
            ProtectedSocketFactory { socket ->
                BrowserVpnService.activeService?.protect(socket) ?: false
            },
        )
        .build()
    val aiClient: AiGateway = AiClient(httpClient)
    val translatorController = TranslatorController(viewModelScope, settingsStore, aiClient)
    val pageImageLoader = PageImageLoader(httpClient)
    val pageTranslatorController = PageTranslationController(
        viewModelScope,
        settingsStore,
        aiClient,
        pageImageLoader,
    )
    val vpnManager: VpnManager? = appContext?.let { VpnManager(it) }

    fun start() {
        browserController.start(restoredTabs())
        refreshHistory()
        refreshDownloads()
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

    fun refreshHistory() {
        history.clear()
        history.addAll(historyStore.all())
    }

    fun refreshDownloads() {
        downloads.clear()
        downloads.addAll(downloadStore.all())
    }

    fun onAppBackground() {
        store.putString(TABS_KEY, encodeStringArray(tabManager.restorableNormalUrls()))
    }

    private fun encodeStringArray(values: List<String>): String =
        values.joinToString(prefix = "[", postfix = "]", separator = ",") { value ->
            buildString {
                append('"')
                for (ch in value) {
                    when (ch) {
                        '"' -> append("\\\"")
                        '\\' -> append("\\\\")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
                    }
                }
                append('"')
            }
        }

    fun restoredTabs(): List<String> {
        val raw = store.getString(TABS_KEY) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val url = array.optString(i)
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    result += url
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    companion object {
        const val TABS_KEY = "tabs_v1"
    }
}
