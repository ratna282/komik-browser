package com.rafiramadhan.komikbrowser.translator

data class TextChunk(
    val indices: List<Int>,
    val blocks: List<String>,
    val context: List<String> = emptyList(),
)

object PageTextChunker {
    const val MAX_BLOCKS = 40
    const val MAX_CHARS = 3500
    const val MAX_CONTEXT_LINES = 2

    /**
     * Pecah blok menjadi chunk. Setiap chunk membawa maks [MAX_CONTEXT_LINES] baris akhir
     * chunk sebelumnya sebagai konteks read-only (tidak diterjemahkan ulang).
     */
    fun chunk(blocks: List<String>, maxContextLines: Int = MAX_CONTEXT_LINES): List<TextChunk> {
        if (blocks.isEmpty()) return emptyList()
        val result = mutableListOf<TextChunk>()
        var indices = mutableListOf<Int>()
        var texts = mutableListOf<String>()
        var chars = 0
        var context: List<String> = emptyList()
        fun emit() {
            if (indices.isEmpty()) return
            result += TextChunk(indices.toList(), texts.toList(), context)
            if (maxContextLines > 0) {
                context = texts.flatMap { it.split('\n') }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .takeLast(maxContextLines)
            }
            indices = mutableListOf()
            texts = mutableListOf()
            chars = 0
        }
        blocks.forEachIndexed { index, block ->
            val size = block.length
            val wouldExceed = indices.isNotEmpty() &&
                (indices.size + 1 > MAX_BLOCKS || chars + size > MAX_CHARS)
            if (wouldExceed) emit()
            indices += index
            texts += block
            chars += size
        }
        emit()
        return result
    }
}
