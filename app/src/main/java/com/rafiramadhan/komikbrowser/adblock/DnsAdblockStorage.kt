package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

class DnsAdblockStorage(val store: KeyValueStore) {
    fun loadConfig(): AdblockConfig {
        val raw = store.getString(CONFIG_KEY) ?: return AdblockConfig()
        return runCatching {
            val json = JSONObject(raw)
            AdblockConfig(
                dohUrl = json.optString("dohUrl"),
                enabled = json.optBoolean("enabled", false),
                adblockEnabled = json.optBoolean("adblockEnabled", true),
                strictMode = json.optBoolean("strictMode", false),
                trackerBlockingMode = trackerModeOf(json),
                filterUrls = stringList(json.opt("filterUrls")),
                customBlockRules = stringValue(json.opt("customBlockRules"), json.opt("filterText")),
                customAllowRules = stringValue(json.opt("customAllowRules"), null),
                autoUpdateFilters = json.optBoolean("autoUpdateFilters", false),
                cosmeticHidingEnabled = json.optBoolean("cosmeticHidingEnabled", false),
                internalDnsEnabled = json.optBoolean("internalDnsEnabled", false),
                popupGuardEnabled = json.optBoolean("popupGuardEnabled", true),
                blockFirstLoad3p = json.optBoolean("blockFirstLoad3p", false),
            )
        }.getOrDefault(AdblockConfig())
    }

    private fun stringList(value: Any?): List<String> {
        val array = value as? JSONArray ?: return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val entry = array.optString(i).trim()
            if (entry.isNotEmpty()) result += entry
        }
        return result
    }

    private fun stringValue(value: Any?, legacy: Any?): String = when (value) {
        is String -> value
        else -> when (legacy) {
            is String -> legacy
            else -> ""
        }
    }

    fun migrateLegacyBrowserSettings(legacyDohUrl: String, legacyEnabled: Boolean): Boolean {
        if (store.getString(CONFIG_KEY) != null) return false
        val url = legacyDohUrl.trim()
        if (url.isEmpty() && !legacyEnabled) return false
        saveConfig(AdblockConfig(dohUrl = url, enabled = legacyEnabled, adblockEnabled = true))
        return true
    }

    fun saveConfig(config: AdblockConfig) {
        val filterUrls = JSONArray()
        config.filterUrls.forEach { filterUrls.put(it) }
        val json = JSONObject()
            .put("dohUrl", config.dohUrl)
            .put("enabled", config.enabled)
            .put("adblockEnabled", config.adblockEnabled)
            .put("strictMode", config.strictMode)
            .put("trackerBlockingMode", config.trackerBlockingMode.name)
            .put("filterUrls", filterUrls)
            .put("customBlockRules", config.customBlockRules)
            .put("customAllowRules", config.customAllowRules)
            .put("autoUpdateFilters", config.autoUpdateFilters)
            .put("cosmeticHidingEnabled", config.cosmeticHidingEnabled)
            .put("internalDnsEnabled", config.internalDnsEnabled)
            .put("popupGuardEnabled", config.popupGuardEnabled)
            .put("blockFirstLoad3p", config.blockFirstLoad3p)
        store.putString(CONFIG_KEY, json.toString())
    }

    private fun trackerModeOf(json: JSONObject): TrackerBlockingMode {
        val stored = json.optString("trackerBlockingMode")
        TrackerBlockingMode.entries.firstOrNull { it.name == stored }?.let { return it }
        if (json.has("trackerBlockingEnabled")) {
            return if (json.optBoolean("trackerBlockingEnabled", true)) {
                TrackerBlockingMode.NORMAL
            } else {
                TrackerBlockingMode.INACTIVE
            }
        }
        return TrackerBlockingMode.NORMAL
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
