package com.rafiramadhan.komikbrowser.translator

data class TextChunk(val indices: List<Int>, val blocks: List<String>)

object PageTextChunker {
    const val MAX_BLOCKS = 40
    const val MAX_CHARS = 3500

    fun chunk(blocks: List<String>): List<TextChunk> {
        if (blocks.isEmpty()) return emptyList()
        val result = mutableListOf<TextChunk>()
        var indices = mutableListOf<Int>()
        var texts = mutableListOf<String>()
        var chars = 0
        blocks.forEachIndexed { index, block ->
            val size = block.length
            val wouldExceed = indices.isNotEmpty() &&
                (indices.size + 1 > MAX_BLOCKS || chars + size > MAX_CHARS)
            if (wouldExceed) {
                result += TextChunk(indices.toList(), texts.toList())
                indices = mutableListOf()
                texts = mutableListOf()
                chars = 0
            }
            indices += index
            texts += block
            chars += size
        }
        if (indices.isNotEmpty()) result += TextChunk(indices.toList(), texts.toList())
        return result
    }
}
