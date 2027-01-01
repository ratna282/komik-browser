package com.rafiramadhan.komikbrowser.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class AiSettings(
    val baseUrl: String = "http://192.168.2.1:20130/v1",
    val apiKey: String = "",
    val model: String = "plan",
    val targetLanguage: String = "Indonesia",
    val styleInstruction: String = "",
)

data class BrowserSettings(
    val searchEngineId: String = "duckduckgo",
    val ai: AiSettings = AiSettings(),
    val dohUrl: String = "",
    val adblockEnabled: Boolean = false,
    val activeProxyId: String? = null,
    val proxyEnabled: Boolean = false,
    val desktopMode: Boolean = false,
    val autoHideToolbar: Boolean = true,
    val autoTranslatePages: Boolean = false,
    val internalDnsEnabled: Boolean = false,
    val translationMode: String = "TEXT",
    val translationVisibleOnly: Boolean = true,
    val readerTheme: String = "default",
    val readerZoom: Int = 100,
    val imageConcurrency: Int = 2,
    val includeUiAttributes: Boolean = false,
    val translateTitle: Boolean = true,
    val skipLikelyNonComic: Boolean = true,
    val themeMode: String = "system",
    val dynamicColor: Boolean = false,
    val showTabStrip: Boolean = false,
)

class AppSettingsStore(private val store: KeyValueStore) {
    private val _state = MutableStateFlow(loadFromStore())
    val state: StateFlow<BrowserSettings> = _state.asStateFlow()

    fun load(): BrowserSettings = _state.value

    @Synchronized
    fun save(settings: BrowserSettings) {
        store.putString(KEY, encode(settings).toString())
        _state.value = settings
    }

    /** Ubah setting secara atomik dari nilai terbaru (aman dari lost update). */
    @Synchronized
    fun update(transform: (BrowserSettings) -> BrowserSettings): BrowserSettings {
        val next = transform(_state.value)
        save(next)
        return next
    }

    private fun loadFromStore(): BrowserSettings {
        val raw = store.getString(KEY) ?: return BrowserSettings()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(BrowserSettings())
    }

    private fun encode(settings: BrowserSettings): JSONObject = JSONObject()
        .put("searchEngineId", settings.searchEngineId)
        .put(
            "ai",
            JSONObject()
                .put("baseUrl", settings.ai.baseUrl)
                .put("apiKey", settings.ai.apiKey)
                .put("model", settings.ai.model)
                .put("targetLanguage", settings.ai.targetLanguage)
                .put("styleInstruction", settings.ai.styleInstruction),
        )
        .put("dohUrl", settings.dohUrl)
        .put("adblockEnabled", settings.adblockEnabled)
        .put("activeProxyId", settings.activeProxyId ?: JSONObject.NULL)
        .put("proxyEnabled", settings.proxyEnabled)
        .put("desktopMode", settings.desktopMode)
        .put("autoHideToolbar", settings.autoHideToolbar)
        .put("autoTranslatePages", settings.autoTranslatePages)
        .put("internalDnsEnabled", settings.internalDnsEnabled)
        .put("translationMode", settings.translationMode)
        .put("translationVisibleOnly", settings.translationVisibleOnly)
        .put("readerTheme", settings.readerTheme)
        .put("readerZoom", settings.readerZoom)
        .put("imageConcurrency", settings.imageConcurrency)
        .put("includeUiAttributes", settings.includeUiAttributes)
        .put("translateTitle", settings.translateTitle)
        .put("skipLikelyNonComic", settings.skipLikelyNonComic)
        .put("themeMode", settings.themeMode)
        .put("dynamicColor", settings.dynamicColor)
        .put("showTabStrip", settings.showTabStrip)

    private fun decode(json: JSONObject): BrowserSettings {
        val defaults = BrowserSettings()
        val aiDefaults = AiSettings()
        val aiJson = json.optJSONObject("ai")
        val ai = if (aiJson == null) {
            aiDefaults
        } else {
            AiSettings(
                baseUrl = aiJson.stringOr("baseUrl", aiDefaults.baseUrl),
                apiKey = aiJson.stringOr("apiKey", aiDefaults.apiKey),
                model = aiJson.stringOr("model", aiDefaults.model),
                targetLanguage = aiJson.stringOr("targetLanguage", aiDefaults.targetLanguage),
                styleInstruction = aiJson.stringOr("styleInstruction", aiDefaults.styleInstruction),
            )
        }
        val activeProxyId = if (json.isNull("activeProxyId")) null else json.stringOr("activeProxyId", "")
        return BrowserSettings(
            searchEngineId = json.stringOr("searchEngineId", defaults.searchEngineId),
            ai = ai,
            dohUrl = json.stringOr("dohUrl", defaults.dohUrl),
            adblockEnabled = json.optBoolean("adblockEnabled", defaults.adblockEnabled),
            activeProxyId = activeProxyId,
            proxyEnabled = json.optBoolean("proxyEnabled", defaults.proxyEnabled),
            desktopMode = json.optBoolean("desktopMode", defaults.desktopMode),
            autoHideToolbar = json.optBoolean("autoHideToolbar", defaults.autoHideToolbar),
            autoTranslatePages = json.optBoolean("autoTranslatePages", defaults.autoTranslatePages),
            internalDnsEnabled = json.optBoolean("internalDnsEnabled", defaults.internalDnsEnabled),
            translationMode = json.stringOr("translationMode", defaults.translationMode),
            translationVisibleOnly = json.optBoolean("translationVisibleOnly", defaults.translationVisibleOnly),
            readerTheme = json.stringOr("readerTheme", defaults.readerTheme),
            readerZoom = json.optInt("readerZoom", defaults.readerZoom),
            imageConcurrency = json.optInt("imageConcurrency", defaults.imageConcurrency).coerceIn(1, 2),
            includeUiAttributes = json.optBoolean("includeUiAttributes", defaults.includeUiAttributes),
            translateTitle = json.optBoolean("translateTitle", defaults.translateTitle),
            skipLikelyNonComic = json.optBoolean("skipLikelyNonComic", defaults.skipLikelyNonComic),
            themeMode = json.stringOr("themeMode", defaults.themeMode),
            dynamicColor = json.optBoolean("dynamicColor", defaults.dynamicColor),
            showTabStrip = json.optBoolean("showTabStrip", defaults.showTabStrip),
        )
    }

    private fun JSONObject.stringOr(name: String, default: String): String =
        if (has(name) && !isNull(name)) optString(name, default) else default

    companion object {
        const val KEY = "browser_settings_v1"
    }
}
