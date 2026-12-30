package com.rafiramadhan.komikbrowser.proxy

import org.json.JSONObject

enum class ProxyType(val jsonValue: String) {
    HTTP("http"),
    HTTPS("https"),
    SOCKS5("socks5"),
}

data class ProxyConfig(
    val id: String,
    val name: String,
    val type: ProxyType,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("type", type.jsonValue)
        .put("host", host)
        .put("port", port)
        .put("username", username ?: JSONObject.NULL)
        .put("password", password ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject): ProxyConfig {
            val type = when (o.optString("type").lowercase()) {
                "http" -> ProxyType.HTTP
                "https" -> ProxyType.HTTPS
                "socks5" -> ProxyType.SOCKS5
                else -> throw IllegalArgumentException("Jenis proxy tidak dikenal.")
            }
            return ProxyConfig(
                id = o.optString("id"),
                name = o.optString("name"),
                type = type,
                host = o.optString("host"),
                port = o.optInt("port"),
                username = if (o.isNull("username")) null else o.optString("username"),
                password = if (o.isNull("password")) null else o.optString("password"),
            )
        }
    }
}
