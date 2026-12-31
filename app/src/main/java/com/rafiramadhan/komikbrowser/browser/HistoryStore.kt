package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(val url: String, val title: String, val visitedAt: Long)

class HistoryStore(
    private val store: KeyValueStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun all(): List<HistoryEntry> = parse(store.getString(KEY))

    fun add(url: String, title: String, isPrivate: Boolean) {
        if (isPrivate || !isWebUrl(url)) return
        val entry = HistoryEntry(url = url, title = title, visitedAt = clock())
        val updated = (listOf(entry) + all().filterNot { it.url == url }).take(MAX_ENTRIES)
        save(updated)
    }

    fun remove(entry: HistoryEntry) {
        save(all().filterNot { it.url == entry.url })
    }

    fun restore(entry: HistoryEntry) {
        if (!isWebUrl(entry.url)) return
        val updated = (listOf(entry) + all().filterNot { it.url == entry.url }).take(MAX_ENTRIES)
        save(updated)
    }

    fun clear() {
        store.remove(KEY)
    }

    private fun parse(raw: String?): List<HistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<HistoryEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                if (url.isEmpty()) continue
                result += HistoryEntry(
                    url = url,
                    title = obj.optString("title"),
                    visitedAt = obj.optLong("visitedAt"),
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun save(entries: List<HistoryEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("url", entry.url)
                    .put("title", entry.title)
                    .put("visitedAt", entry.visitedAt),
            )
        }
        store.putString(KEY, array.toString())
    }

    private fun isWebUrl(url: String): Boolean =
        url.startsWith("http://") || url.startsWith("https://")

    companion object {
        const val KEY = "history_v1"
        const val MAX_ENTRIES = 500
    }
}
