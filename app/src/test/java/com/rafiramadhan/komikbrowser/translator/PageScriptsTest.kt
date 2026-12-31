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
                PageImage("https://s.test/a.jpg", 800, 1200, mimeType = "image/jpeg"),
                PageImage("data:image/png;base64,AAAA", 500, 500, mimeType = "image/png"),
                PageImage("http://s.test/b.webp", 100, 100, likelyNonComic = true, mimeType = "image/webp"),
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

    @Test fun collectImagesScriptSupportsLazySrcsetCanvasLimitAndVisible() {
        val script = PageScripts.collectImagesScript()
        listOf(
            "data-src",
            "data-original",
            "data-lazy-src",
            "srcset",
            "data-srcset",
            "toDataURL",
            "data-kb-img",
            "data-kb-img-key",
            "visible",
            "getBoundingClientRect",
            "data-echo",
            "data-url",
            "data-lazy",
            "source[srcset]",
            "backgroundImage",
            "url(",
            "MAX_CANVAS_PIXELS",
            "4000000",
            "likelyNonComic",
            "image/svg+xml",
        ).forEach { token ->
            assertTrue("missing $token", script.contains(token))
        }
        // Batas keras lama 150 gambar sudah dihapus.
        assertFalse(script.contains(">= 150"))
        assertFalse(script.contains("dataUrl = (current.indexOf('blob:') === 0"))
    }

    @Test fun parseImagesAcceptsDataUriKeyAndFlagsNonComic() {
        val raw = "[{\"src\":\"data:image/png;base64,AAAA\",\"width\":500,\"height\":500,\"key\":\"kbimg-1\",\"likelyNonComic\":false}," +
            "{\"src\":\"https://a.test/icon.png\",\"width\":120,\"height\":120,\"key\":\"kbimg-2\",\"likelyNonComic\":true}," +
            "{\"src\":\"https://a.test/logo.svg\",\"width\":500,\"height\":500}]"
        val images = PageScripts.parseImages(raw)
        assertEquals(2, images.size)
        assertEquals("kbimg-1", images[0].key)
        assertEquals("image/png", images[0].mimeType)
        assertTrue(images[1].likelyNonComic)
    }

    @Test fun dynamicObserverScriptThrottlesAndIgnoresOverlayAndMarks() {
        val script = PageScripts.dynamicImageObserverScript()
        assertTrue(script.contains("MutationObserver"))
        assertTrue(script.contains("THROTTLE_MS = 1200"))
        assertTrue(script.contains("kb-tr-overlay-root"))
        assertTrue(script.contains("data-kb-tr"))
        assertTrue(script.contains("__kbImgObserverCleanup"))
        assertTrue(PageScripts.removeDynamicImageObserverScript().contains("__kbImgObserverCleanup"))
    }

    @Test fun parseImagesReadsVisibleAndDefaultsTrue() {
        val raw = "[{\"src\":\"https://a.test/1.jpg\",\"width\":300,\"height\":400,\"visible\":false}," +
            "{\"src\":\"https://a.test/2.jpg\",\"width\":300,\"height\":400}]"
        val images = PageScripts.parseImages(raw)
        assertEquals(2, images.size)
        assertFalse(images[0].visible)
        assertTrue(images[1].visible)
    }

    @Test fun applyImageOverlayScriptBuildsFixedRootWithScrollAndResizeObserver() {
        val script = PageScripts.applyImageOverlayScript(
            listOf(
                PageImageOverlay(
                    "https://a.test/1.jpg",
                    listOf(TranslationBlock(BlockRect(100f, 200f, 500f, 300f), "Halo", "Hello")),
                ),
            ),
        )
        assertTrue(script.contains("kb-tr-overlay-root"))
        assertTrue(script.contains("pointerEvents"))
        assertTrue(script.contains("getBoundingClientRect"))
        assertTrue(script.contains("scroll"))
        assertTrue(script.contains("ResizeObserver"))
        assertTrue(script.contains("a.test"))
        assertTrue(script.contains("\"src\""))
        assertTrue(script.contains("Hello"))
        assertTrue(script.contains("position = 'fixed'"))
        assertTrue(script.contains("data-kb-img") || script.contains("document.images"))
        assertTrue(script.contains("visualViewport"))
        assertTrue(script.contains("vv.addEventListener('resize', schedule)"))
        assertTrue(script.contains("vv.addEventListener('scroll', schedule)"))
        assertTrue(script.contains("vv.removeEventListener('resize', schedule)"))
        assertTrue(script.contains("requestAnimationFrame"))
        assertTrue(script.contains("fitFontSize"))
        assertTrue(script.contains("MIN_FONT_PX"))
        assertTrue(script.contains("MAX_FONT_PX"))
        assertTrue(script.contains("darkBubble"))
        assertTrue(script.contains("rgba(17,17,17,0.92)"))
    }

    @Test fun collectTextScriptPagingSkipsMarkedAndExpandsSelector() {
        val first = PageScripts.collectTextScript()
        assertTrue(first.contains("a,button,label,summary,legend"))
        assertTrue(first.contains("data-kb-tr"))
        assertTrue(first.contains("kb-tr-overlay-root"))
        assertTrue(first.contains("kb-reader"))
        assertTrue(first.contains("var doReset = true"))

        val next = PageScripts.collectTextScript(reset = false)
        assertTrue(next.contains("getAttribute('data-kb-tr')"))
        assertTrue(next.contains("var doReset = false"))
        assertTrue(next.contains("80"))
    }

    @Test fun removeImageOverlayScriptRemovesRootAndCleanup() {
        val script = PageScripts.removeImageOverlayScript()
        assertTrue(script.contains("kb-tr-overlay-root"))
        assertTrue(script.contains("__kbTrOverlayCleanup"))
        assertTrue(script.contains("removeChild"))
    }

    @Test fun domMarkerScriptChecksBothMarkersAndParses() {
        val script = PageScripts.domMarkerScript()
        assertTrue(script.contains("data-kb-tr"))
        assertTrue(script.contains("kb-tr-overlay-root"))
        val parsed = PageScripts.parseDomMarker("\"{\\\"hasText\\\":true,\\\"hasImage\\\":false}\"")
        assertEquals(DomMarkerState(hasText = true, hasImage = false), parsed)
        assertEquals(DomMarkerState(), PageScripts.parseDomMarker("null"))
        assertEquals(DomMarkerState(), PageScripts.parseDomMarker("garbage"))
    }

    @Test fun collectTextWrapsTextNodesInlineMarkupAndRestoresCleanly() {
        val collect = PageScripts.collectTextScript()
        assertTrue(collect.contains("__kbTrWrapped"))
        assertTrue(collect.contains("replaceChild"))
        assertTrue(collect.contains("createTextNode"))
        assertTrue(collect.contains("__kbTrOriginalText"))
        assertTrue(collect.contains("data-kb-tr-attr"))
        val restore = PageScripts.restoreTextScript()
        assertTrue(restore.contains("__kbTrWrapped"))
        assertTrue(restore.contains("__kbTrOriginalText"))
        assertTrue(restore.contains("createTextNode"))
        assertTrue(restore.contains("data-kb-tr-attr"))
    }

    @Test fun collectTextUsesMonotonicIdsDedupeAndNoHardCap() {
        val collect = PageScripts.collectTextScript()
        assertTrue(collect.contains("__kbTrNextId"))
        assertTrue(collect.contains("__kbTrDedupe"))
        assertTrue(collect.contains("window.__kbTrNextId = window.__kbTrNextId + 1"))
        assertFalse(collect.contains("chosen.length >= 80"))
        assertTrue(collect.contains("maxCount: 80"))
    }

    @Test fun collectTextCoversSameOriginIframesShadowDomAttrsFiltersAndTitle() {
        val collect = PageScripts.collectTextScript(includeAttrs = true, includeTitle = true)
        assertTrue(collect.contains("contentDocument"))
        assertTrue(collect.contains("shadowRoot"))
        assertTrue(collect.contains("placeholder"))
        assertTrue(collect.contains("aria-label"))
        assertTrue(collect.contains("isTranslatable"))
        assertTrue(collect.contains("https?"))
        assertTrue(collect.contains("@"))
        assertTrue(collect.contains("document.title"))
        assertTrue(collect.contains("__kbTrTitleId"))
        assertTrue(collect.contains("var includeAttrs = true"))
        assertTrue(collect.contains("var includeTitle = true"))
        val defaults = PageScripts.collectTextScript()
        assertTrue(defaults.contains("var includeAttrs = false"))
        assertTrue(defaults.contains("var includeTitle = false"))
        val apply = PageScripts.applyTranslationsScript(listOf("Halo"))
        assertTrue(apply.contains("__kbTrTitleId"))
        assertTrue(apply.contains("data-kb-tr-attr"))
    }
}
