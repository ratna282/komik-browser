package com.rafiramadhan.komikbrowser.proxy

data class ProxySettings(
    val enabled: Boolean = false,
    val type: ProxyType = ProxyType.HTTP,
    val host: String = "",
    val port: Int = 0,
    val username: String? = null,
    val password: String? = null,
    val bypassList: List<String> = emptyList(),
    val proxyAiRequests: Boolean = false,
    val proxyDohRequests: Boolean = false,
    val activeProxyId: String? = null,
) {
    fun hasAuth(): Boolean = !username.isNullOrBlank() || !password.isNullOrBlank()

    fun toProxyConfig(): ProxyConfig = ProxyConfig(
        id = activeProxyId ?: "",
        name = "",
        type = type,
        host = host.trim(),
        port = port,
        username = username?.takeIf { it.isNotEmpty() },
        password = password?.takeIf { it.isNotEmpty() },
    )
}

enum class ProxyMode { OFF, DIRECT, BRIDGE }

data class ProxyTestResult(
    val ok: Boolean,
    val latencyMs: Long,
    val message: String,
)

data class ProxyApplyResult(
    val ok: Boolean,
    val mode: ProxyMode,
    val webViewSupported: Boolean,
    val warning: String? = null,
    val error: String? = null,
)

interface ProxyOverrideSink {
    fun apply(host: String, port: Int, bypass: List<String>)
    fun clear()
}
