package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

class DnsAdblockStorage(private val store: KeyValueStore) {
    fun loadConfig(): AdblockConfig {
        val raw = store.getString(CONFIG_KEY) ?: return AdblockConfig()
        return runCatching {
            val json = JSONObject(raw)
            val urls = json.optJSONArray("filterUrls") ?: JSONArray()
            val list = mutableListOf<String>()
            for (i in 0 until urls.length()) {
                val url = urls.optString(i).trim()
                if (url.isNotEmpty()) list += url
            }
            AdblockConfig(
                dohUrl = json.optString("dohUrl"),
                enabled = json.optBoolean("enabled", false),
                strictMode = json.optBoolean("strictMode", false),
                filterText = if (json.has("filterText")) json.optString("filterText") else AdblockConfig.DEFAULT_FILTERS,
                filterUrls = list,
            )
        }.getOrDefault(AdblockConfig())
    }

    fun saveConfig(config: AdblockConfig) {
        val urls = JSONArray()
        config.filterUrls.forEach { urls.put(it) }
        val json = JSONObject()
            .put("dohUrl", config.dohUrl)
            .put("enabled", config.enabled)
            .put("strictMode", config.strictMode)
            .put("filterText", config.filterText)
            .put("filterUrls", urls)
        store.putString(CONFIG_KEY, json.toString())
    }

    fun whitelist(): List<String> {
        val raw = store.getString(WHITELIST_KEY) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val host = array.optString(i).trim().lowercase()
                if (host.isNotEmpty()) result += host
            }
            result
        }.getOrDefault(emptyList())
    }

    fun saveWhitelist(hosts: List<String>) {
        val array = JSONArray()
        hosts.distinct().forEach { array.put(it) }
        store.putString(WHITELIST_KEY, array.toString())
    }

    fun blockedCount(): Int = store.getString(BLOCKED_COUNT_KEY)?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    fun saveBlockedCount(value: Int) {
        store.putString(BLOCKED_COUNT_KEY, value.coerceAtLeast(0).toString())
    }

    companion object {
        const val CONFIG_KEY = "adblock_config_v1"
        const val WHITELIST_KEY = "adblock_whitelist_v1"
        const val BLOCKED_COUNT_KEY = "adblock_blocked_count_v1"
    }
}
