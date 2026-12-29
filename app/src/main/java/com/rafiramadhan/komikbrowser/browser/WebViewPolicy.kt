package com.rafiramadhan.komikbrowser.browser

import java.net.URI

object WebViewPolicy {
    fun isAllowedNavigation(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun historyLabel(url: String, title: String?): String {
        val trimmed = title?.trim()
        if (!trimmed.isNullOrEmpty()) return trimmed
        val host = runCatching { URI(url).host }.getOrNull()
        return if (host.isNullOrBlank()) url else host
    }
}
