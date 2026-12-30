package com.rafiramadhan.komikbrowser.proxy

import android.os.Handler
import android.os.Looper
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import java.util.concurrent.Executor

/**
 * Applies proxy settings to WebView's process-wide ProxyController. Safe no-op
 * on WebView builds without PROXY_OVERRIDE support.
 */
fun isWebViewProxyOverrideSupported(): Boolean =
    runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }.getOrDefault(false)

class AndroidWebViewProxySink(
    private val isSupported: () -> Boolean = ::isWebViewProxyOverrideSupported,
    private val executor: Executor = Executor { command -> Handler(Looper.getMainLooper()).post(command) },
) : ProxyOverrideSink {
    override fun apply(host: String, port: Int, bypass: List<String>) {
        runCatching {
            if (!isSupported()) return
            val builder = androidx.webkit.ProxyConfig.Builder()
            bypass.forEach { rule ->
                runCatching { builder.addBypassRule(rule) }
            }
            builder.addDirect()
            builder.addProxyRule("$host:$port")
            ProxyController.getInstance().setProxyOverride(builder.build(), executor) {}
        }
    }

    override fun clear() {
        runCatching {
            if (!isSupported()) return
            ProxyController.getInstance().clearProxyOverride(executor) {}
        }
    }
}
