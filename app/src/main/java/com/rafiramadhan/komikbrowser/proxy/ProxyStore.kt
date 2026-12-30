package com.rafiramadhan.komikbrowser.proxy

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray

class ProxyStore(private val store: KeyValueStore) {
    fun all(): List<ProxyConfig> {
        val raw = store.getString(KEY) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    runCatching { ProxyConfig.fromJson(obj) }.getOrNull()?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun byId(id: String): ProxyConfig? = all().firstOrNull { it.id == id }

    fun save(proxy: ProxyConfig) {
        val list = all().toMutableList()
        val index = list.indexOfFirst { it.id == proxy.id }
        if (index >= 0) list[index] = proxy else list.add(proxy)
        write(list)
    }

    fun remove(id: String) {
        write(all().filterNot { it.id == id })
    }

    private fun write(list: List<ProxyConfig>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        store.putString(KEY, array.toString())
    }

    companion object {
        const val KEY = "proxies_v1"
    }
}
