package com.rafiramadhan.komikbrowser.browser

class WebViewPool<T : Any>(
    val maxSize: Int = 3,
    private val onEvict: (String, T) -> Unit = { _, _ -> },
) {
    private val entries = LinkedHashMap<String, T>()

    val size: Int get() = entries.size

    fun get(id: String): T? = entries[id]

    fun contains(id: String): Boolean = entries.containsKey(id)

    fun touch(id: String) {
        val value = entries.remove(id) ?: return
        entries[id] = value
    }

    fun put(id: String, value: T) {
        entries.remove(id)
        entries[id] = value
        while (entries.size > maxSize) {
            val eldest = entries.entries.iterator()
            val entry = eldest.next()
            eldest.remove()
            onEvict(entry.key, entry.value)
        }
    }

    fun remove(id: String): T? = entries.remove(id)

    fun ids(): List<String> = entries.keys.toList()

    fun clear() {
        entries.clear()
    }
}
