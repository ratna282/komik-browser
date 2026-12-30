package com.rafiramadhan.komikbrowser.browser

import org.json.JSONArray
import org.json.JSONObject

data class SavedTab(val url: String, val title: String, val scrollY: Int)

object TabStateCodec {
    fun encode(tabs: List<BrowserTab>): String {
        val array = JSONArray()
        tabs.filter { !it.isPrivate && it.content == null && isSafeUrl(it.url) }.forEach { tab ->
            array.put(
                JSONObject()
                    .put("url", tab.url)
                    .put("title", tab.title)
                    .put("scrollY", tab.scrollY),
            )
        }
        return array.toString().replace("\\/", "/")
    }

    fun decode(raw: String?): List<SavedTab> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<SavedTab>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                if (!isSafeUrl(url)) continue
                result += SavedTab(
                    url = url,
                    title = obj.optString("title").ifBlank { "Tab baru" },
                    scrollY = obj.optInt("scrollY", 0).coerceAtLeast(0),
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun encodeUrls(tabs: List<BrowserTab>): String {
        val values = tabs.filter { !it.isPrivate && it.content == null && isSafeUrl(it.url) }.mapNotNull { it.url }
        return encodeUrlList(values)
    }

    fun encodeUrlList(values: List<String>): String =
        values.filter { isSafeUrl(it) }.joinToString(prefix = "[", postfix = "]", separator = ",") { value ->
            buildString {
                append('"')
                for (ch in value) {
                    when (ch) {
                        '"' -> append("\\\"")
                        '\\' -> append("\\\\")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
                    }
                }
                append('"')
            }
        }

    fun decodeUrls(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val url = array.optString(i)
                if (isSafeUrl(url)) result += url
            }
            result
        }.getOrDefault(emptyList())
    }

    fun isSafeUrl(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        return value.startsWith("http://") || value.startsWith("https://")
    }
}
