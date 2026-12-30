package com.rafiramadhan.komikbrowser.vpn

import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

enum class VpnMode { DNS_ONLY, FULL }

data class VpnConfig(
    val mode: VpnMode,
    val dohUrl: String,
    val proxy: ProxyConfig? = null,
) {
    init {
        val parsed = dohUrl.trim().toHttpUrlOrNull()
        require(parsed != null && parsed.isHttps) { "DoH URL harus https." }
        require(mode != VpnMode.FULL || proxy != null) { "Mode FULL wajib memakai proxy." }
    }

    fun toJson(): String {
        val json = JSONObject()
            .put("mode", if (mode == VpnMode.DNS_ONLY) "dns" else "full")
            .put("dohUrl", dohUrl.trim())
        if (proxy != null) {
            json.put("proxy", proxy.toJson())
        }
        return json.toString()
    }

    companion object {
        fun fromJson(raw: String): VpnConfig {
            val json = JSONObject(raw)
            val mode = when (json.getString("mode").lowercase()) {
                "dns" -> VpnMode.DNS_ONLY
                "full" -> VpnMode.FULL
                else -> throw IllegalArgumentException("Mode VPN tidak dikenal.")
            }
            val proxy = if (json.isNull("proxy")) {
                null
            } else {
                json.optJSONObject("proxy")?.let { ProxyConfig.fromJson(it) }
            }
            return VpnConfig(mode, json.getString("dohUrl"), proxy)
        }
    }
}
