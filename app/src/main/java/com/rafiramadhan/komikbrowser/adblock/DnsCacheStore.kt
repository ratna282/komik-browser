package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * Cache DNS persisten (LRU, maksimal 2.000 entri) dengan TTL dan jam yang
 * dapat diinjeksi untuk pengujian. Entri yang diblokir diprioritaskan untuk
 * dipertahankan saat eviksi.
 */
class DnsCacheStore(
    private val store: KeyValueStore,
    private val clockMs: () -> Long = System::currentTimeMillis,
    val maxEntries: Int = MAX_ENTRIES,
) {
    private data class Entry(
        val lookup: DohLookup,
        val expiresAtMs: Long,
        var lastAccessMs: Long,
    )

    private var dohUrl: String = ""
    private var loaded = false
    private val entries = LinkedHashMap<String, Entry>()

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        entries.clear()
        dohUrl = ""
        val raw = store.getString(KEY) ?: return
        runCatching {
            val json = JSONObject(raw)
            dohUrl = json.optString("dohUrl", "")
            val map = json.optJSONObject("entries") ?: return@runCatching
            val now = clockMs()
            for (host in map.keys()) {
                val obj = map.optJSONObject(host) ?: continue
                val lookup = parseLookup(obj) ?: continue
                val expires = obj.optLong("expiresAt", 0L)
                if (expires <= now) continue
                val lastAccess = obj.optLong("lastAccess", now)
                entries[host.lowercase()] = Entry(lookup, expires, lastAccess)
            }
        }
        if (entries.size > maxEntries) trimTo(maxEntries)
    }

    private fun parseLookup(obj: JSONObject): DohLookup? {
        return runCatching {
            val addresses = mutableListOf<String>()
            val array = obj.optJSONArray("addresses")
            if (array != null) {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) addresses += value
                }
            }
            DohLookup(
                blocked = obj.optBoolean("blocked", false),
                addresses = addresses,
                ttlSeconds = obj.optLong("ttl", 60L).coerceAtLeast(0L),
            )
        }.getOrNull()
    }

    @Synchronized
    fun get(host: String): DohLookup? {
        ensureLoaded()
        val key = host.trim().lowercase()
        if (key.isEmpty()) return null
        val entry = entries[key] ?: return null
        val now = clockMs()
        if (entry.expiresAtMs <= now) {
            entries.remove(key)
            persist()
            return null
        }
        entry.lastAccessMs = now
        return entry.lookup
    }

    @Synchronized
    fun put(host: String, lookup: DohLookup, dohUrl: String, expiresAtMs: Long) {
        ensureLoaded()
        val key = host.trim().lowercase()
        if (key.isEmpty()) return
        if (this.dohUrl != dohUrl.trim()) {
            entries.clear()
            this.dohUrl = dohUrl.trim()
        }
        entries[key] = Entry(lookup, expiresAtMs, clockMs())
        if (entries.size > maxEntries) trimTo(maxEntries)
        persist()
    }

    @Synchronized
    fun onDohUrlChanged(dohUrl: String) {
        ensureLoaded()
        val next = dohUrl.trim()
        if (this.dohUrl != next) {
            entries.clear()
            this.dohUrl = next
            persist()
        }
    }

    @Synchronized
    fun clear() {
        ensureLoaded()
        entries.clear()
        persist()
    }

    @Synchronized
    fun size(): Int {
        ensureLoaded()
        val now = clockMs()
        entries.entries.removeIf { it.value.expiresAtMs <= now }
        return entries.size
    }

    private fun trimTo(limit: Int) {
        while (entries.size > limit) {
            var victim: String? = null
            var victimAccess = Long.MAX_VALUE
            // Pertahankan entri blocked=true lebih dulu: eviksi entri allowed tertua.
            for ((key, entry) in entries) {
                if (entry.lookup.blocked) continue
                if (entry.lastAccessMs < victimAccess) {
                    victim = key
                    victimAccess = entry.lastAccessMs
                }
            }
            if (victim == null) {
                for ((key, entry) in entries) {
                    if (entry.lastAccessMs < victimAccess) {
                        victim = key
                        victimAccess = entry.lastAccessMs
                    }
                }
            }
            if (victim == null) break
            entries.remove(victim)
        }
    }

    private fun persist() {
        runCatching {
            val map = JSONObject()
            for ((key, entry) in entries) {
                val obj = JSONObject()
                    .put("blocked", entry.lookup.blocked)
                    .put("addresses", JSONArray().apply { entry.lookup.addresses.forEach { put(it) } })
                    .put("ttl", entry.lookup.ttlSeconds)
                    .put("expiresAt", entry.expiresAtMs)
                    .put("lastAccess", entry.lastAccessMs)
                map.put(key, obj)
            }
            val root = JSONObject()
                .put("dohUrl", dohUrl)
                .put("entries", map)
            store.putString(KEY, root.toString())
        }
    }

    companion object {
        const val KEY = "adblock_dns_cache_v1"
        const val MAX_ENTRIES = 2000
    }
}
