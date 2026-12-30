package com.rafiramadhan.komikbrowser.proxy

import com.rafiramadhan.komikbrowser.util.LatencyFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

class BrowserProxyController(
    private val sink: ProxyOverrideSink,
    private val supportsWebViewOverride: () -> Boolean = { true },
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val probe: suspend (ProxyConfig, String, Int) -> Unit = { config, host, port ->
        LocalProxyBridge.connectViaUpstream(config, host, port).close()
    },
    private val aiHostProvider: () -> String? = { null },
    private val dohHostProvider: () -> String? = { null },
) {
    @Volatile private var currentSettings: ProxySettings = ProxySettings()
    private var bridge: LocalProxyBridge? = null
    private var bridgeConfig: ProxyConfig? = null

    fun webViewSupported(): Boolean = runCatching { supportsWebViewOverride() }.getOrDefault(false)

    fun modeFor(settings: ProxySettings): ProxyMode {
        if (!settings.enabled) return ProxyMode.OFF
        return if (settings.type == ProxyType.SOCKS5 || settings.hasAuth()) ProxyMode.BRIDGE else ProxyMode.DIRECT
    }

    fun validate(settings: ProxySettings): String? {
        if (!settings.enabled) return null
        if (settings.host.isBlank()) return "Host proxy wajib diisi."
        if (settings.port !in 1..65535) return "Port proxy harus 1-65535."
        if (settings.host.any { it.isWhitespace() }) return "Host proxy tidak valid."
        return null
    }

    fun bypassRules(settings: ProxySettings, extraHosts: List<String> = emptyList()): List<String> {
        val rules = linkedSetOf("localhost", "127.0.0.1", "<local>")
        settings.host.trim().lowercase().takeIf { it.isNotEmpty() }?.let(rules::add)
        settings.bypassList.forEach { entry ->
            entry.trim().lowercase().takeIf { it.isNotEmpty() }?.let(rules::add)
        }
        extraHosts.forEach { entry ->
            entry.trim().lowercase().takeIf { it.isNotEmpty() }?.let(rules::add)
        }
        return rules.toList()
    }

    fun okHttpProxy(
        settings: ProxySettings,
        uri: URI? = null,
        aiHost: String? = aiHostProvider(),
        dohHost: String? = dohHostProvider(),
    ): Proxy? {
        if (!settings.enabled || validate(settings) != null) return null
        val targetHost = uri?.host?.lowercase()
        if (targetHost != null) {
            if (aiHost != null && targetHost == aiHost.lowercase() && !settings.proxyAiRequests) return null
            if (dohHost != null && targetHost == dohHost.lowercase() && !settings.proxyDohRequests) return null
            if (bypassRules(settings).any { matchesBypass(targetHost, it) }) return null
        }
        return when (modeFor(settings)) {
            ProxyMode.OFF -> null
            ProxyMode.DIRECT -> Proxy(Proxy.Type.HTTP, InetSocketAddress(settings.host.trim(), settings.port))
            ProxyMode.BRIDGE -> {
                val port = ensureBridge(settings)
                Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port))
            }
        }
    }

    fun apply(settings: ProxySettings): ProxyApplyResult {
        currentSettings = settings
        val supported = webViewSupported()
        if (!settings.enabled) {
            stopBridge()
            return try {
                sink.clear()
                ProxyApplyResult(ok = true, mode = ProxyMode.OFF, webViewSupported = supported)
            } catch (e: Exception) {
                ProxyApplyResult(
                    ok = false,
                    mode = ProxyMode.OFF,
                    webViewSupported = supported,
                    error = e.message ?: "Gagal mematikan proxy.",
                )
            }
        }
        val error = validate(settings)
        if (error != null) {
            return ProxyApplyResult(ok = false, mode = ProxyMode.OFF, webViewSupported = supported, error = error)
        }
        val mode = modeFor(settings)
        return try {
            val host: String
            val port: Int
            if (mode == ProxyMode.BRIDGE) {
                host = "127.0.0.1"
                port = ensureBridge(settings)
            } else {
                stopBridge()
                host = settings.host.trim()
                port = settings.port
            }
            sink.apply(host, port, bypassRules(settings))
            ProxyApplyResult(
                ok = true,
                mode = mode,
                webViewSupported = supported,
                warning = if (supported) null else WEBVIEW_WARNING,
            )
        } catch (e: Exception) {
            ProxyApplyResult(
                ok = false,
                mode = mode,
                webViewSupported = supported,
                error = e.message ?: "Gagal menerapkan proxy.",
            )
        }
    }

    fun proxySelector(): ProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = try {
            listOf(okHttpProxy(currentSettings, uri, aiHostProvider(), dohHostProvider()) ?: Proxy.NO_PROXY)
        } catch (_: Exception) {
            listOf(Proxy.NO_PROXY)
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) = Unit
    }

    suspend fun testProxy(settings: ProxySettings): ProxyTestResult {
        val error = validate(settings)
        if (error != null) return ProxyTestResult(ok = false, latencyMs = 0L, message = error)
        val config = settings.toProxyConfig()
        val started = clockMs()
        return try {
            withContext(Dispatchers.IO) {
                probe(config, PROBE_HOST, PROBE_PORT)
            }
            val latency = (clockMs() - started).coerceAtLeast(0L)
            ProxyTestResult(
                ok = true,
                latencyMs = latency,
                message = "Proxy terhubung (${LatencyFormatter.formatLatencyMs(latency)}).",
            )
        } catch (e: Exception) {
            val latency = (clockMs() - started).coerceAtLeast(0L)
            val reason = e.message?.takeIf { it.isNotBlank() } ?: "Tes proxy gagal."
            ProxyTestResult(
                ok = false,
                latencyMs = latency,
                message = "$reason (${LatencyFormatter.formatLatencyMs(latency)})",
            )
        }
    }

    fun close() {
        stopBridge()
    }

    private fun ensureBridge(settings: ProxySettings): Int {
        val config = settings.toProxyConfig()
        synchronized(this) {
            val existing = bridge
            if (existing != null && existing.isRunning && bridgeConfig == config) return existing.start()
            existing?.stop()
            val next = LocalProxyBridge(config)
            val port = next.start()
            bridge = next
            bridgeConfig = config
            return port
        }
    }

    private fun stopBridge() {
        synchronized(this) {
            bridge?.stop()
            bridge = null
            bridgeConfig = null
        }
    }

    private fun matchesBypass(host: String, rule: String): Boolean = when {
        rule == "*" -> true
        rule == "<local>" -> !host.contains('.')
        rule.startsWith("*.") -> host == rule.substring(2) || host.endsWith(rule.substring(1))
        rule.startsWith(".") -> host == rule.substring(1) || host.endsWith(rule)
        else -> host == rule
    }

    companion object {
        const val WEBVIEW_WARNING =
            "WebView perangkat ini belum mendukung PROXY_OVERRIDE. Proxy tetap dipakai untuk permintaan internal browser."
        private const val PROBE_HOST = "example.com"
        private const val PROBE_PORT = 80
    }
}
