package com.rafiramadhan.komikbrowser.browser

import android.content.Intent
import android.net.Uri
import org.json.JSONObject

object BrowserLinks {
    private val EXTERNAL_SCHEMES = setOf("mailto", "tel", "sms", "market", "intent", "whatsapp")

    fun isExternalScheme(url: String): Boolean {
        val scheme = url.trim().substringBefore(':', "").lowercase()
        return scheme in EXTERNAL_SCHEMES
    }

    fun toExternalUri(url: String): String? {
        val trimmed = url.trim()
        if (!isExternalScheme(trimmed)) return null
        val lower = trimmed.lowercase()
        if (!lower.startsWith("intent:")) return trimmed
        return runCatching {
            val body = trimmed.substringAfter("intent:")
            val uri = body.substringBefore("#Intent;")
            val extras = body.substringAfter("#Intent;", "")
            val parts = extras.split(';')
            val query = parts.firstOrNull { it.startsWith("S.") && !it.startsWith("S.browser_fallback_url=") }
                ?.substringAfter("S.")
                ?.takeIf { it.contains("=") }
            val scheme = parts.firstOrNull { it.startsWith("scheme=") }?.substringAfter("=")?.substringBefore("/")
            val fallback = parts.firstOrNull { it.startsWith("S.browser_fallback_url=") }
                ?.substringAfter("=")
                ?.takeIf { it.isNotBlank() }
            when {
                uri.isBlank() -> fallback
                else -> {
                    val hostPart = uri.removePrefix("//")
                    val base = when {
                        uri.contains("://") -> uri
                        !scheme.isNullOrBlank() -> "$scheme://$hostPart"
                        else -> fallback
                    }
                    if (base == null) {
                        null
                    } else if (query != null) {
                        val separator = if (base.contains('?')) "&" else "?"
                        "$base$separator$query"
                    } else {
                        base
                    }
                }
            }
        }.getOrNull()?.let { candidate ->
            val scheme = candidate.substringBefore(':', "").lowercase()
            if (scheme == "http" || scheme == "https") candidate else null
        }
    }

    fun buildExternalIntent(url: String): Intent? {
        val uri = toExternalUri(url) ?: return null
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return null
        return Intent(Intent.ACTION_VIEW, parsed).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun shareIntent(url: String, title: String?): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun parseIntentExtras(raw: String): Map<String, String> = runCatching {
        val result = mutableMapOf<String, String>()
        val extras = raw.substringAfter("#Intent;", "").substringBefore("end")
        extras.split(';').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) result[part.substring(0, eq)] = part.substring(eq + 1)
        }
        result
    }.getOrDefault(emptyMap())

    fun deepLinkJson(uri: String): String = JSONObject().put("url", uri).toString()
}
