package com.rafiramadhan.komikbrowser.proxy

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

class ProxyStorage(private val store: KeyValueStore) {
    fun load(): ProxySettings {
        val raw = store.getString(KEY)
        if (raw != null) return parse(raw)
        val migrated = migrateLegacy() ?: return ProxySettings()
        save(migrated)
        return migrated
    }

    fun save(settings: ProxySettings) {
        store.putString(KEY, encode(settings).toString())
    }

    private fun parse(raw: String): ProxySettings = runCatching {
        val json = JSONObject(raw)
        val bypass = mutableListOf<String>()
        json.optJSONArray("bypassList")?.let { array ->
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { it.isNotBlank() }?.let(bypass::add)
            }
        }
        ProxySettings(
            enabled = json.optBoolean("enabled", false),
            type = parseType(json.optString("type")),
            host = json.optString("host"),
            port = json.optInt("port"),
            username = if (json.isNull("username")) null else json.optString("username").takeIf { it.isNotEmpty() },
            password = if (json.isNull("password")) null else json.optString("password").takeIf { it.isNotEmpty() },
            bypassList = bypass,
            proxyAiRequests = json.optBoolean("proxyAiRequests", false),
            proxyDohRequests = json.optBoolean("proxyDohRequests", false),
            activeProxyId = if (json.isNull("activeProxyId")) null else json.optString("activeProxyId").takeIf { it.isNotEmpty() },
        )
    }.getOrDefault(ProxySettings())

    private fun encode(settings: ProxySettings): JSONObject = JSONObject()
        .put("enabled", settings.enabled)
        .put("type", settings.type.jsonValue)
        .put("host", settings.host)
        .put("port", settings.port)
        .put("username", settings.username ?: JSONObject.NULL)
        .put("password", settings.password ?: JSONObject.NULL)
        .put("bypassList", JSONArray().apply { settings.bypassList.forEach { put(it) } })
        .put("proxyAiRequests", settings.proxyAiRequests)
        .put("proxyDohRequests", settings.proxyDohRequests)
        .put("activeProxyId", settings.activeProxyId ?: JSONObject.NULL)

    private fun migrateLegacy(): ProxySettings? {
        val legacyRaw = store.getString(LEGACY_SETTINGS_KEY) ?: return null
        val legacy = runCatching { JSONObject(legacyRaw) }.getOrNull() ?: return null
        if (!legacy.optBoolean("proxyEnabled", false)) return null
        val activeId = legacy.optString("activeProxyId").takeIf { it.isNotBlank() } ?: return null
        val proxy = ProxyStore(store).byId(activeId) ?: return null
        return ProxySettings(
            enabled = true,
            type = proxy.type,
            host = proxy.host,
            port = proxy.port,
            username = proxy.username,
            password = proxy.password,
            activeProxyId = proxy.id,
        )
    }

    companion object {
        const val KEY = "proxy_config_v1"
        private const val LEGACY_SETTINGS_KEY = "browser_settings_v1"

        fun parseType(value: String): ProxyType = when (value.lowercase()) {
            "socks5" -> ProxyType.SOCKS5
            "https" -> ProxyType.HTTPS
            else -> ProxyType.HTTP
        }
    }
}
