package com.rafiramadhan.komikbrowser.browser

class WebViewPool<T : Any>(
    val maxSize: Int = 3,
    /** Tab yang dilindungi (mis. sedang menerjemahkan) tidak boleh di-evict. */
    private val protectedPredicate: (String) -> Boolean = { false },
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
            val victim = entries.entries.firstOrNull { !protectedPredicate(it.key) } ?: break
            entries.remove(victim.key)
            onEvict(victim.key, victim.value)
        }
    }

    fun remove(id: String): T? = entries.remove(id)

    fun ids(): List<String> = entries.keys.toList()

    fun values(): List<T> = entries.values.toList()

    fun clear() {
        entries.clear()
    }
}
