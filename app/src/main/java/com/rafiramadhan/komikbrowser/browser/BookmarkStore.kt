package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

data class Bookmark(val url: String, val title: String, val createdAt: Long)

class BookmarkStore(
    private val store: KeyValueStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun all(): List<Bookmark> = parse(store.getString(KEY)).sortedByDescending { it.createdAt }

    fun find(url: String): Bookmark? = all().firstOrNull { it.url == url }

    fun add(url: String, title: String): Bookmark? {
        if (!isWeb(url)) return null
        val existing = parse(store.getString(KEY))
        if (existing.any { it.url == url }) return existing.first { it.url == url }
        val bookmark = Bookmark(url, title.trim().ifBlank { url }, clock())
        save((listOf(bookmark) + existing).take(MAX_ENTRIES))
        return bookmark
    }

    fun remove(url: String) {
        save(parse(store.getString(KEY)).filterNot { it.url == url })
    }

    fun update(url: String, title: String): Bookmark? {
        if (!isWeb(url)) return null
        val items = parse(store.getString(KEY))
        val existing = items.firstOrNull { it.url == url } ?: return null
        val updated = existing.copy(title = title.trim().ifBlank { existing.title })
        save(items.map { if (it.url == url) updated else it })
        return updated
    }

    fun toggle(url: String, title: String): Boolean {
        if (find(url) != null) {
            remove(url)
            return false
        }
        return add(url, title) != null
    }

    fun clear() {
        store.remove(KEY)
    }

    private fun parse(raw: String?): List<Bookmark> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<Bookmark>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                if (!isWeb(url)) continue
                result += Bookmark(
                    url = url,
                    title = obj.optString("title").ifBlank { url },
                    createdAt = obj.optLong("createdAt"),
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun save(items: List<Bookmark>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("createdAt", item.createdAt),
            )
        }
        store.putString(KEY, array.toString())
    }

    private fun isWeb(url: String): Boolean =
        url.startsWith("http://") || url.startsWith("https://")

    companion object {
        const val KEY = "bookmarks_v1"
        const val MAX_ENTRIES = 300
    }
}
