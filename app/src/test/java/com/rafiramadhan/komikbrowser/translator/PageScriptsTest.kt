package com.rafiramadhan.komikbrowser.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PageScriptsTest {
    @Test fun collectTextScriptMarksBlocksAndStoresOriginalHtml() {
        val script = PageScripts.collectTextScript()

        assertTrue(script.contains("data-kb-tr"))
        assertTrue(script.contains("__kbTrOriginal"))
        assertTrue(script.contains("JSON.stringify"))
        assertTrue(script.contains("innerHTML"))
    }

    @Test fun applyTranslationsScriptEmbedsTranslationsAsJsonAndRestoreScriptRestoresHtml() {
        val apply = PageScripts.applyTranslationsScript(listOf("Halo", null, "Dunia"))

        assertTrue(apply.contains("[\"Halo\",null,\"Dunia\"]"))
        assertTrue(apply.contains("textContent"))
        val restore = PageScripts.restoreTextScript()
        assertTrue(restore.contains("innerHTML"))
        assertTrue(restore.contains("__kbTrOriginal"))
        assertTrue(restore.contains("removeAttribute"))
    }

    @Test fun collectImagesScriptFiltersAndDeduplicates() {
        val script = PageScripts.collectImagesScript()

        assertTrue(script.contains("document.images"))
        assertTrue(script.contains("naturalWidth"))
        assertTrue(script.contains("JSON.stringify"))
    }

    @Test fun parseTextBlocksDecodesNestedJsonStringResult() {
        val raw = "\"[\\\"Halo\\\",\\\"Dunia\\\"]\""

        assertEquals(listOf("Halo", "Dunia"), PageScripts.parseTextBlocks(raw))
        assertEquals(listOf("Halo"), PageScripts.parseTextBlocks("[\"Halo\"]"))
    }

    @Test fun parseTextBlocksHandlesNullAndInvalidInput() {
        listOf(null, "", "null", "bukan json", "{}", "[]").forEach { raw ->
            assertEquals("raw=$raw", emptyList<String>(), PageScripts.parseTextBlocks(raw))
        }
    }

    @Test fun parseImagesKeepsHttpImagesWithReasonableSize() {
        val raw = """
            "[
              {\"src\":\"https://s.test/a.jpg\",\"width\":800,\"height\":1200},
              {\"src\":\"https://s.test/icon.png\",\"width\":32,\"height\":32},
              {\"src\":\"data:image/png;base64,AAAA\",\"width\":500,\"height\":500},
              {\"src\":\"http://s.test/b.webp\",\"width\":100,\"height\":100}
            ]"
        """.trimIndent()

        val images = PageScripts.parseImages(raw)

        assertEquals(
            listOf(
                PageImage("https://s.test/a.jpg", 800, 1200),
                PageImage("http://s.test/b.webp", 100, 100),
            ),
            images,
        )
    }

    @Test fun parseImagesHandlesNullAndInvalidInput() {
        assertEquals(emptyList<PageImage>(), PageScripts.parseImages(null))
        assertEquals(emptyList<PageImage>(), PageScripts.parseImages("null"))
        assertEquals(emptyList<PageImage>(), PageScripts.parseImages("bukan json"))
    }

    @Test fun preparePlainTextScriptDetectsPlainPagesAndBuildsParagraphSpans() {
        val script = PageScripts.preparePlainTextScript("text/plain; charset=utf-8")

        assertTrue(script.contains("text/plain"))
        assertTrue(script.contains("PRE"))
        assertTrue(script.contains("data-kb-tr"))
        assertTrue(script.contains("kb-reader"))
        assertTrue(script.contains("__kbPlainBlocks"))
        assertTrue(script.contains("__kbTrOriginal"))
        assertTrue(script.contains("JSON.stringify"))
        assertTrue(PageScripts.preparePlainTextScript().contains("return 'null'"))
    }

    @Test fun parsePlainTextReturnsNullForNonPlainPages() {
        listOf(null, "", "null", "\"null\"", "\"bukan array\"", "{}", "123").forEach { raw ->
            assertEquals("raw=$raw", null, PageScripts.parsePlainText(raw))
        }
    }

    @Test fun parsePlainTextDecodesNestedJsonArrayString() {
        val raw = "\"[\\\"Satu paragraf\\\",\\\"Dua\\\"]\""
        assertEquals(listOf("Satu paragraf", "Dua"), PageScripts.parsePlainText(raw))
        assertEquals(listOf("A", "B"), PageScripts.parsePlainText("[\" A \",\"\",\"B\"]"))
        assertEquals(emptyList<String>(), PageScripts.parsePlainText("[]"))
    }

    @Test fun plainTextThemeScriptEmbedsThemeZoomAndReaderStyles() {
        val dark = PageScripts.plainTextThemeScript("dark", 150)
        assertTrue(dark.contains("\"dark\""))
        assertTrue(dark.contains("var zoom = 150"))
        assertTrue(dark.contains("#121212"))
        assertTrue(dark.contains("kb-reader"))
        assertTrue(dark.contains("document.querySelectorAll('#kb-reader [data-kb-tr]')"))

        val clamped = PageScripts.plainTextThemeScript("sepia", 999)
        assertTrue(clamped.contains("var zoom = 300"))
        assertTrue(clamped.contains("#f4ecd8"))
        assertTrue(PageScripts.plainTextThemeScript("aneh", 10).contains("var zoom = 50"))
    }
}
