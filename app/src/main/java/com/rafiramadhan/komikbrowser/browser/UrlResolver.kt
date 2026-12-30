package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.search.SearchEngine
import java.net.URLEncoder

object UrlResolver {
    private val DOMAIN = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(:\\d+)?(/.*)?$")
    private val LOCAL = Regex("^(localhost|127\\.0\\.0\\.1)(:\\d+)?(/.*)?$", RegexOption.IGNORE_CASE)

    fun resolve(input: String, engine: SearchEngine): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it.isWhitespace() }) return search(trimmed, engine)
        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) return trimmed
        if (LOCAL.matches(trimmed)) return "http://$trimmed"
        if (DOMAIN.matches(trimmed)) return "https://$trimmed"
        return search(trimmed, engine)
    }

    private fun search(query: String, engine: SearchEngine): String =
        engine.template.replace("%s", URLEncoder.encode(query, "UTF-8"))
}
