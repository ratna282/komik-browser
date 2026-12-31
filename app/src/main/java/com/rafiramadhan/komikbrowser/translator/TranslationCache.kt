package com.rafiramadhan.komikbrowser.translator

import android.os.Handler
import android.os.Looper
import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class TranslationCache(
    private val store: KeyValueStore? = null,
    private val maxMemory: Int = 200,
    private val maxPersist: Int = 60,
) {
    private val memory = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > maxMemory
    }
    private var dirty = false
    private val handler: Handler? = runCatching { Handler(Looper.getMainLooper()) }.getOrNull()
    private val flushRunnable = Runnable { flush() }

    init {
        loadPersisted()
    }

    /** Jumlah entri (teks + gambar) di memori. */
    @Synchronized
    fun entryCount(): Int = memory.size

    /** Tulis segera seluruh perubahan tertunda ke penyimpanan. */
    @Synchronized
    fun flush() {
        if (!dirty) return
        dirty = false
        persist()
    }

    private fun schedulePersist() {
        dirty = true
        val h = handler
        if (h == null || Looper.getMainLooper() == null) {
            flush()
            return
        }
        runCatching {
            h.removeCallbacks(flushRunnable)
            h.postDelayed(flushRunnable, FLUSH_DEBOUNCE_MS)
        }.onFailure { flush() }
    }

    private fun loadPersisted() {
        val raw = store?.getString(KEY) ?: return
        runCatching {
            val json = JSONObject(raw)
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = json.optString(key)
                if (key.isNotBlank() && value.isNotBlank()) {
                    memory[key] = value
                    while (memory.size > maxMemory) {
                        val oldest = memory.entries.firstOrNull()?.key ?: break
                        memory.remove(oldest)
                    }
                }
            }
        }
    }

    private fun persist() {
        val target = store ?: return
        val json = JSONObject()
        val entries = memory.entries.toList()
        val start = (entries.size - maxPersist).coerceAtLeast(0)
        entries.subList(start, entries.size).forEach { (key, value) -> json.put(key, value) }
        target.putString(KEY, json.toString())
    }

    /** Kunci teks selalu memuat metadata bahasa, gaya, model, dan versi prompt. */
    fun textKey(
        block: String,
        language: String,
        style: String,
        model: String = "",
        promptVersion: String = PROMPT_VERSION,
    ): String =
        sha256Hex(
            "text\u0000${language.trim().lowercase()}\u0000${style.trim()}\u0000${model.trim()}\u0000$promptVersion\u0000$block"
                .toByteArray(Charsets.UTF_8),
        )

    /** Kunci gambar (penuh maupun slice) memuat metadata yang sama seperti kunci teks. */
    fun imageKey(
        bytes: ByteArray,
        language: String = "",
        style: String = "",
        model: String = "",
        promptVersion: String = PROMPT_VERSION,
    ): String {
        val meta = "image\u0000${language.trim().lowercase()}\u0000${style.trim()}\u0000${model.trim()}\u0000$promptVersion\u0000"
        return sha256Hex(meta.toByteArray(Charsets.UTF_8) + sha256Hex(bytes).toByteArray(Charsets.UTF_8))
    }

    @Synchronized
    fun getText(key: String): String? = memory[key]

    @Synchronized
    fun putText(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        memory[key] = value
        schedulePersist()
    }

    @Synchronized
    fun getImage(key: String): List<TranslationBlock>? {
        val raw = memory[key] ?: return null
        return decodeImage(raw)
    }

    @Synchronized
    fun putImage(key: String, blocks: List<TranslationBlock>) {
        if (key.isBlank()) return
        memory[key] = encodeImage(blocks)
        schedulePersist()
    }

    @Synchronized
    fun clear() {
        handler?.removeCallbacks(flushRunnable)
        dirty = false
        memory.clear()
        store?.putString(KEY, "{}")
    }

    fun clearCache() = clear()

    private fun encodeImage(blocks: List<TranslationBlock>): String {
        val array = JSONArray()
        blocks.forEach { block ->
            array.put(
                JSONObject()
                    .put("l", block.rect.left.toDouble())
                    .put("t", block.rect.top.toDouble())
                    .put("r", block.rect.right.toDouble())
                    .put("b", block.rect.bottom.toDouble())
                    .put("o", block.original)
                    .put("tr", block.translated),
            )
        }
        return array.toString()
    }

    private fun decodeImage(raw: String): List<TranslationBlock>? = runCatching {
        val array = JSONArray(raw)
        val result = mutableListOf<TranslationBlock>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rect = BlockRect(
                left = obj.optDouble("l", 0.0).toFloat(),
                top = obj.optDouble("t", 0.0).toFloat(),
                right = obj.optDouble("r", 0.0).toFloat(),
                bottom = obj.optDouble("b", 0.0).toFloat(),
            )
            val translated = obj.optString("tr")
            if (translated.isBlank()) continue
            result += TranslationBlock(rect, obj.optString("o"), translated)
        }
        result
    }.getOrNull()

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** Naik ke v2: entri lama tanpa metadata diabaikan aman. */
        const val KEY = "translation_cache_v2"
        const val PROMPT_VERSION = "2.1"
        const val FLUSH_DEBOUNCE_MS = 400L
    }
}
