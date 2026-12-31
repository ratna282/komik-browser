package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class DownloadEntry(
    val id: String,
    val url: String,
    val fileName: String,
    val status: String,
    val createdAt: Long,
)

class DownloadStore(
    private val store: KeyValueStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    fun all(): List<DownloadEntry> = parse(store.getString(KEY))

    fun add(url: String, fileName: String, status: String, isPrivate: Boolean): DownloadEntry? {
        if (isPrivate) return null
        val entry = DownloadEntry(
            id = idFactory(),
            url = url,
            fileName = fileName,
            status = status,
            createdAt = clock(),
        )
        save(listOf(entry) + all())
        return entry
    }

    fun remove(id: String) {
        save(all().filterNot { it.id == id })
    }

    fun restore(entry: DownloadEntry) {
        save(listOf(entry) + all().filterNot { it.id == entry.id })
    }

    fun clear() {
        store.remove(KEY)
    }

    private fun parse(raw: String?): List<DownloadEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<DownloadEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isEmpty()) continue
                result += DownloadEntry(
                    id = id,
                    url = obj.optString("url"),
                    fileName = obj.optString("fileName"),
                    status = obj.optString("status"),
                    createdAt = obj.optLong("createdAt"),
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun save(entries: List<DownloadEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("url", entry.url)
                    .put("fileName", entry.fileName)
                    .put("status", entry.status)
                    .put("createdAt", entry.createdAt),
            )
        }
        store.putString(KEY, array.toString())
    }

    companion object {
        const val KEY = "downloads_v1"
    }
}
