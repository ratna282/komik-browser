package com.rafiramadhan.komikbrowser.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTextChunkerTest {
    @Test fun emptyInputReturnsNoChunks() {
        assertTrue(PageTextChunker.chunk(emptyList()).isEmpty())
    }

    @Test fun shortBlocksStayInSingleChunkWithOriginalIndices() {
        val chunks = PageTextChunker.chunk(listOf("A", "B", "C", "D"))
        assertEquals(1, chunks.size)
        assertEquals(listOf(0, 1, 2, 3), chunks.single().indices)
        assertEquals(listOf("A", "B", "C", "D"), chunks.single().blocks)
    }

    @Test fun splitsAtFortyBlocksPreservingIndices() {
        val blocks = (0 until 85).map { "blok-$it" }
        val chunks = PageTextChunker.chunk(blocks)
        assertEquals(listOf(40, 40, 5), chunks.map { it.blocks.size })
        assertEquals((0 until 85).toList(), chunks.flatMap { it.indices })
        assertEquals(blocks, chunks.flatMap { it.blocks })
    }

    @Test fun splitsAtCharLimit() {
        val blocks = listOf("a".repeat(2000), "b".repeat(2000), "c".repeat(500))
        val chunks = PageTextChunker.chunk(blocks)
        assertEquals(listOf(listOf(0), listOf(1, 2)), chunks.map { it.indices })
        assertTrue(chunks.all { chunk -> chunk.blocks.sumOf { it.length } <= PageTextChunker.MAX_CHARS })
    }

    @Test fun longBlockAloneInItsOwnChunk() {
        val long = "x".repeat(5000)
        val chunks = PageTextChunker.chunk(listOf(long, "pendek", "lain"))
        assertEquals(2, chunks.size)
        assertEquals(listOf(0), chunks[0].indices)
        assertEquals(listOf(long), chunks[0].blocks)
        assertEquals(listOf(1, 2), chunks[1].indices)
    }

    @Test fun exactlyLimitStaysTogether() {
        val blocks = List(PageTextChunker.MAX_BLOCKS) { "a" }
        assertEquals(1, PageTextChunker.chunk(blocks).size)
        val chars = listOf("a".repeat(PageTextChunker.MAX_CHARS))
        assertEquals(listOf(0), PageTextChunker.chunk(chars).single().indices)
    }
}
