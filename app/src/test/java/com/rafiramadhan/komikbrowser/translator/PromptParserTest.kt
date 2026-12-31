package com.rafiramadhan.komikbrowser.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PromptParserTest {
    @Test fun systemPromptContainsLanguageAndStyle() {
        val prompt = PromptBuilder.systemPrompt("Indonesia", "bahasa gaul")

        assertTrue(prompt.contains("Indonesia"))
        assertTrue(prompt.contains("bahasa gaul"))
        assertTrue(prompt.contains("Kamu penerjemah komik"))
    }

    @Test fun systemPromptOmitsStyleWhenBlank() {
        val prompt = PromptBuilder.systemPrompt("Indonesia", "   ")

        assertTrue(prompt.contains("Indonesia"))
        assertFalse(prompt.contains("Gaya tambahan"))
    }

    @Test fun textUserPromptContainsInput() {
        val prompt = PromptBuilder.textUserPrompt("Halo komik")

        assertTrue(prompt.contains("Halo komik"))
    }

    @Test fun imageUserPromptMentionsDimensionsAndBlocksSchema() {
        val prompt = PromptBuilder.imageUserPrompt(1000, 2000)

        assertTrue(prompt.contains("lebar=1000"))
        assertTrue(prompt.contains("tinggi=2000"))
        assertTrue(prompt.contains("blocks"))
        assertTrue(prompt.contains("0-1000"))
        assertTrue(prompt.contains("\"x1\""))
        assertTrue(prompt.contains("\"translated\""))
    }

    @Test fun parseImageReadsFencedJsonAndScalesCoordinates() {
        val content = """
            Berikut hasilnya:
            ```json
            {"blocks":[{"x1":0,"y1":0,"x2":500,"y2":500,"original":"Halo","translated":"Hello"}]}
            ```
        """.trimIndent()

        val blocks = ResponseParser.parseImage(content, 1000, 2000)

        assertEquals(1, blocks.size)
        assertEquals(
            TranslationBlock(
                rect = BlockRect(0f, 0f, 500f, 1000f),
                original = "Halo",
                translated = "Hello",
            ),
            blocks.single(),
        )
    }

    @Test fun parseImageClampsCoordinatesToImageBounds() {
        val content = "{\"blocks\":[{\"x1\":-50,\"y1\":-10,\"x2\":1500,\"y2\":2500,\"original\":\"A\",\"translated\":\"B\"}]}"

        val blocks = ResponseParser.parseImage(content, 1000, 2000)

        assertEquals(BlockRect(0f, 0f, 1000f, 2000f), blocks.single().rect)
        assertEquals("A", blocks.single().original)
        assertEquals("B", blocks.single().translated)
    }

    @Test fun parseImageDropsInvalidBlocks() {
        val content = """
            {"blocks":[
              {"x1":0,"y1":0,"x2":500,"y2":500,"original":"A","translated":"  "},
              {"x1":500,"y1":0,"x2":500,"y2":500,"original":"B","translated":"B"},
              {"x1":600,"y1":0,"x2":400,"y2":500,"original":"C","translated":"C"},
              {"x1":0,"y1":500,"x2":500,"y2":500,"original":"D","translated":"D"},
              {"x1":0,"y1":0,"x2":500,"original":"E","translated":"E"},
              {"x1":100,"y1":100,"x2":200,"y2":200,"original":"F","translated":"F"}
            ]}
        """.trimIndent()

        val blocks = ResponseParser.parseImage(content, 1000, 2000)

        assertEquals(1, blocks.size)
        assertEquals("F", blocks.single().translated)
        assertEquals(BlockRect(100f, 200f, 200f, 400f), blocks.single().rect)
    }

    @Test fun parseImageAcceptsEmptyBlocksArray() {
        assertTrue(ResponseParser.parseImage("{\"blocks\":[]}", 1000, 2000).isEmpty())
    }

    @Test fun parseImageThrowsAiExceptionOnInvalidInput() {
        listOf("bukan json", "{\"foo\":[]}", "{\"blocks\":\"nope\"}", "").forEach { raw ->
            val error = runCatching { ResponseParser.parseImage(raw, 1000, 2000) }.exceptionOrNull()
            assertTrue("input=$raw error=$error", error is AiException)
            assertEquals("Respons model bukan JSON yang valid.", error!!.message)
        }
    }

    @Test fun parseTextTrimsResult() {
        assertEquals("Halo", ResponseParser.parseText("  Halo  "))
        assertEquals("", ResponseParser.parseText("   "))
    }

    @Test fun pageTextSystemPromptContainsLanguageAndStyle() {
        val prompt = PromptBuilder.pageTextSystemPrompt("Indonesia", "bahasa gaul")

        assertTrue(prompt.contains("Indonesia"))
        assertTrue(prompt.contains("bahasa gaul"))
        assertTrue(prompt.contains("JSON"))
        assertFalse(PromptBuilder.pageTextSystemPrompt("Indonesia", "  ").contains("Gaya tambahan"))
    }

    @Test fun pageTextUserPromptNumbersEveryBlockAndAsksJson() {
        val prompt = PromptBuilder.pageTextUserPrompt(listOf("Halo", "Dunia"))

        assertTrue(prompt.contains("[0] Halo"))
        assertTrue(prompt.contains("[1] Dunia"))
        assertTrue(prompt.contains("translations"))
        assertTrue(prompt.contains("\"id\""))
    }

    @Test fun pageTextUserPromptIncludesReadOnlyContextMaxTwoLines() {
        val prompt = PromptBuilder.pageTextUserPrompt(
            listOf("Lanjutan"),
            context = listOf("Baris satu", "Baris dua", "Baris tiga"),
        )
        assertTrue(prompt.contains("Konteks sebelum ini"))
        assertTrue(prompt.contains("Baris dua"))
        assertTrue(prompt.contains("Baris tiga"))
        assertFalse(prompt.contains("Baris satu"))
        assertTrue(prompt.contains("[0] Lanjutan"))
    }

    @Test fun parsePageTranslationsReadsFencedJsonAndKeepsMissingIdsNull() {
        val content = """
            Berikut:
            ```json
            {"translations":[{"id":2,"text":" Dua "},{"id":0,"text":"Nol"},{"id":9,"text":"Luar"},{"id":0,"text":"Duplikat"}]}
            ```
        """.trimIndent()

        val result = ResponseParser.parsePageTranslations(content, 3)

        assertEquals(listOf("Nol", null, "Dua"), result)
    }

    @Test fun parsePageTranslationsThrowsOnInvalidInput() {
        listOf("bukan json", "{\"foo\":[]}", "{\"translations\":\"nope\"}", "").forEach { raw ->
            val error = runCatching { ResponseParser.parsePageTranslations(raw, 2) }.exceptionOrNull()
            assertTrue("input=$raw error=$error", error is AiException)
            assertEquals("Respons model bukan JSON yang valid.", error!!.message)
        }
    }

    @Test fun imageTextPromptAndSystemContainSchemaDimensionsAndStyle() {
        val prompt = PromptBuilder.imageTextPrompt(800, 1200)
        assertTrue(prompt.contains("hasText"))
        assertTrue(prompt.contains("blocks"))
        assertTrue(prompt.contains("lebar=800"))
        assertTrue(prompt.contains("tinggi=1200"))
        assertTrue(prompt.contains("0-1000"))
        assertTrue(prompt.contains("hasText\":false"))

        val system = PromptBuilder.imageTextSystemPrompt("Indonesia", "santai")
        assertTrue(system.contains("Indonesia"))
        assertTrue(system.contains("santai"))
        assertTrue(system.contains("JSON"))
        assertFalse(PromptBuilder.imageTextSystemPrompt("Indonesia", " ").contains("Gaya tambahan"))
    }

    @Test fun parseImageTextHandlesNoTextAndBlocks() {
        val none = ResponseParser.parseImageText("{\"hasText\":false,\"blocks\":[]}", 1000, 2000)
        assertFalse(none.hasText)
        assertTrue(none.blocks.isEmpty())

        val content = """
            {"hasText":true,"blocks":[
              {"x1":100,"y1":200,"x2":500,"y2":300,"original":"Halo","translated":"Hello"},
              {"x1":10,"y1":10,"x2":20,"y2":20,"original":"Tanpa terjemahan"}
            ]}
        """.trimIndent()
        val result = ResponseParser.parseImageText(content, 1000, 2000)
        assertTrue(result.hasText)
        assertEquals(2, result.blocks.size)
        assertEquals(BlockRect(100f, 400f, 500f, 600f), result.blocks[0].rect)
        assertEquals("Hello", result.blocks[0].translated)
        assertEquals("Tanpa terjemahan", result.blocks[1].translated)
    }

    @Test fun parseImageTextThrowsOnInvalidJson() {
        listOf("bukan json", "{\"foo\":1}", "{\"hasText\":true,\"blocks\":\"x\"}").forEach { raw ->
            val error = runCatching { ResponseParser.parseImageText(raw, 100, 100) }.exceptionOrNull()
            assertTrue("input=$raw error=$error", error is AiException)
        }
    }
}
