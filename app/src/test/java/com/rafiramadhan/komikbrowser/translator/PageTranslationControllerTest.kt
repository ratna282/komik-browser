package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class PageTranslationControllerTest {
    private class FakeGateway : AiGateway {
        var pageResult: List<String?> = emptyList()
        var pageError: Exception? = null
        var pageGate: CompletableDeferred<Unit>? = null
        var imageResult: List<TranslationBlock> = emptyList()
        var imageError: Exception? = null
        var imageGate: CompletableDeferred<Unit>? = null
        val pageCalls = mutableListOf<Pair<AiSettings, List<String>>>()
        val pageResults = ArrayDeque<List<String?>>()
        val translationsDuringCalls = mutableListOf<List<PageTextTranslation>?>()
        var loadingDuringPageCall: Boolean? = null
        var loadingDuringImageCall: Boolean? = null
        var controller: PageTranslationController? = null

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()
        override suspend fun translateText(settings: AiSettings, text: String): String = text
        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> {
            loadingDuringImageCall = controller?.state?.value?.isLoading
            imageGate?.await()
            imageError?.let { throw it }
            return imageResult
        }

        override suspend fun testConnection(settings: AiSettings) = Unit

        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
            pageCalls += settings to blocks
            translationsDuringCalls += controller?.state?.value?.translations
            loadingDuringPageCall = controller?.state?.value?.isLoading
            pageGate?.await()
            pageError?.let { throw it }
            return if (pageResults.isNotEmpty()) pageResults.removeFirst() else pageResult
        }
    }

    private class FakeImageLoader : PageImageLoader(OkHttpClient()) {
        var result: PageImageBytes = PageImageBytes(byteArrayOf(1, 2), "image/png")
        var error: Exception? = null
        val calls = mutableListOf<List<String?>>()

        override suspend fun load(
            url: String,
            referer: String?,
            userAgent: String?,
            cookie: String?,
        ): PageImageBytes {
            calls += listOf(url, referer, userAgent, cookie)
            error?.let { throw it }
            return result
        }
    }

    private val store = InMemoryKeyValueStore()
    private val settingsStore = AppSettingsStore(store)
    private val gateway = FakeGateway()
    private val loader = FakeImageLoader()

    private fun TestScope.newController(cache: TranslationCache? = null): PageTranslationController =
        PageTranslationController(this, settingsStore, gateway, loader, cache).also { gateway.controller = it }

    @Test fun translateTextWithEmptyBlocksShowsErrorWithoutCallingGateway() = runTest {
        val controller = newController()

        controller.translateText()
        advanceUntilIdle()

        assertEquals("Tidak ada teks di halaman.", controller.state.value.error)
        assertTrue(gateway.pageCalls.isEmpty())
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun translateTextBuildsTranslationsForNonBlankIdsAndShowsLoading() = runTest {
        settingsStore.save(BrowserSettings(ai = AiSettings(model = "mimo")))
        gateway.pageResult = listOf("Hello", null, "  ", "World")
        val controller = newController()
        controller.onTextBlocks(listOf("Halo", "Dua", "Tiga", "Empat"))

        controller.translateText()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(listOf(0, 3), state.translations!!.map { it.index })
        assertEquals("Halo", state.translations!!.first().original)
        assertEquals("Hello", state.translations!!.first().translated)
        assertEquals("World", state.translations!!.last().translated)
        assertEquals("mimo", gateway.pageCalls.single().first.model)
        assertEquals(listOf("Halo", "Dua", "Tiga", "Empat"), gateway.pageCalls.single().second)
        assertEquals(true, gateway.loadingDuringPageCall)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertFalse(state.applied)

        controller.markApplied()
        assertTrue(controller.state.value.applied)
        controller.restore()
        assertFalse(controller.state.value.applied)
        assertNull(controller.state.value.translations)
    }

    @Test fun translateTextSurfacesAiErrorAndAllMissingTranslationsError() = runTest {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))

        gateway.pageError = AiException("HTTP 500: error")
        controller.translateText()
        advanceUntilIdle()
        assertEquals("HTTP 500: error", controller.state.value.error)
        assertNull(controller.state.value.translations)
        assertFalse(controller.state.value.isLoading)

        gateway.pageError = null
        gateway.pageResult = listOf<String?>(null)
        controller.translateText()
        advanceUntilIdle()
        assertEquals("Tidak ada teks yang diterjemahkan.", controller.state.value.error)
        assertNull(controller.state.value.translations)
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun setModeSwitchesModeAndOnImagesStoresList() = runTest {
        val controller = newController()

        controller.setMode(PageTranslationMode.IMAGE)
        assertEquals(PageTranslationMode.IMAGE, controller.state.value.mode)
        val images = listOf(PageImage("https://s.test/a.jpg", 800, 1200))
        controller.onImages(images)
        assertEquals(images, controller.state.value.images)
        assertEquals(PageTranslationMode.IMAGE, controller.state.value.mode)
    }

    @Test fun selectImageLoadsBytesAndPassesImageDimensionsToGateway() = runTest {
        val block = TranslationBlock(BlockRect(0f, 0f, 100f, 100f), "Halo", "Hello")
        gateway.imageResult = listOf(block)
        val controller = newController()
        val image = PageImage("https://s.test/a.jpg", 800, 1200)

        controller.selectImage(image, referer = "https://s.test/page", userAgent = "UA", cookie = "c=1")
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(listOf(block), state.imageResult)
        assertEquals(image, state.selectedImage)
        assertEquals(loader.result, state.selectedImageBytes)
        assertNull(state.error)
        assertFalse(state.isLoading)
        assertEquals(
            listOf("https://s.test/a.jpg", "https://s.test/page", "UA", "c=1"),
            loader.calls.single(),
        )
        assertEquals(true, gateway.loadingDuringImageCall)
    }

    @Test fun openPanelAndNewBlocksDiscardInFlightTextResult() = runTest {
        val controller = newController()
        val gate = CompletableDeferred<Unit>()
        gateway.pageGate = gate
        gateway.pageResult = listOf("Old")
        controller.onTextBlocks(listOf("Lama"))

        controller.translateText()
        advanceUntilIdle()
        assertTrue(controller.state.value.isLoading)

        controller.openPanel()
        controller.onTextBlocks(listOf("Baru"))
        gate.complete(Unit)
        advanceUntilIdle()

        val state = controller.state.value
        assertNull(state.translations)
        assertFalse(state.isLoading)
        assertFalse(state.applied)
    }

    @Test fun openPanelDiscardsInFlightImageResult() = runTest {
        val controller = newController()
        val gate = CompletableDeferred<Unit>()
        gateway.imageGate = gate
        gateway.imageResult = listOf(TranslationBlock(BlockRect(0f, 0f, 100f, 100f), "Halo", "Hello"))

        controller.selectImage(PageImage("https://s.test/a.jpg", 800, 1200))
        advanceUntilIdle()
        assertTrue(controller.state.value.isLoading)

        controller.openPanel()
        gate.complete(Unit)
        advanceUntilIdle()

        val state = controller.state.value
        assertNull(state.imageResult)
        assertNull(state.selectedImage)
        assertFalse(state.isLoading)
    }

    @Test fun selectImageSurfacesLoaderAndGatewayErrors() = runTest {
        val controller = newController()
        val image = PageImage("https://s.test/a.jpg", 800, 1200)

        loader.error = AiException("Gagal mengunduh gambar halaman.")
        controller.selectImage(image)
        advanceUntilIdle()
        assertEquals("Gagal mengunduh gambar halaman.", controller.state.value.error)
        assertNull(controller.state.value.imageResult)
        assertFalse(controller.state.value.isLoading)

        loader.error = null
        gateway.imageError = AiException("HTTP 401: invalid api key")
        controller.selectImage(image)
        advanceUntilIdle()
        assertEquals("HTTP 401: invalid api key", controller.state.value.error)
        assertNull(controller.state.value.imageResult)
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun translateTextBatchesOverFortyBlocksAndReportsProgress() = runTest {
        val controller = newController()
        val blocks = (0 until 45).map { "Teks $it" }
        controller.onTextBlocks(blocks)
        gateway.pageResults.add(List(40) { "EN-$it" })
        gateway.pageResults.add(List(5) { "EN-${it + 40}" })

        controller.translateText()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(2, gateway.pageCalls.size)
        assertEquals(40, gateway.pageCalls[0].second.size)
        assertEquals(blocks.take(40), gateway.pageCalls[0].second)
        assertEquals(5, gateway.pageCalls[1].second.size)
        assertEquals(blocks.drop(40), gateway.pageCalls[1].second)
        assertEquals(2, state.progressTotal)
        assertEquals(2, state.progressChunk)
        assertEquals((0 until 45).toList(), state.translations!!.map { it.index })
        assertEquals("EN-44", state.translations!!.last().translated)
        assertFalse(state.applied)
        assertNull(state.error)
        assertFalse(state.isLoading)
    }

    @Test fun translateTextSplitsByCharacterLimitAndLongBlock() = runTest {
        val controller = newController()
        val longBlock = "x".repeat(4000)
        val blocks = listOf("a".repeat(2000), "b".repeat(2000), longBlock)
        controller.onTextBlocks(blocks)
        gateway.pageResults.add(listOf("A"))
        gateway.pageResults.add(listOf("B"))
        gateway.pageResults.add(listOf("X"))

        controller.translateText()
        advanceUntilIdle()

        assertEquals(3, gateway.pageCalls.size)
        assertEquals(listOf(listOf("a".repeat(2000))), gateway.pageCalls.map { it.second }.take(1))
        assertEquals(listOf("b".repeat(2000)), gateway.pageCalls[1].second)
        assertEquals(listOf(longBlock), gateway.pageCalls[2].second)
        assertEquals(listOf(0, 1, 2), controller.state.value.translations!!.map { it.index })
        assertEquals(3, controller.state.value.progressTotal)
    }

    @Test fun partialBatchResultIsAppliedBeforeNextBatch() = runTest {
        val controller = newController()
        val blocks = (0 until 41).map { "B$it" }
        controller.onTextBlocks(blocks)
        gateway.pageResults.add(List(40) { if (it == 0) "Pertama" else null })
        gateway.pageResults.add(listOf("Terakhir"))

        controller.translateText()
        advanceUntilIdle()

        val partialDuringSecondCall = gateway.translationsDuringCalls[1]!!
        assertEquals(listOf(0), partialDuringSecondCall.map { it.index })
        assertEquals("Pertama", partialDuringSecondCall.single().translated)

        val state = controller.state.value
        assertEquals(listOf(0, 40), state.translations!!.map { it.index })
        assertEquals("Terakhir", state.translations!!.last().translated)
        assertFalse(state.applied)
        assertNull(state.error)
    }

    @Test fun errorInSecondBatchKeepsFirstBatchAndReportsError() = runTest {
        val controller = newController()
        val blocks = (0 until 45).map { "B$it" }
        controller.onTextBlocks(blocks)
        val failingGateway = object : AiGateway by gateway {
            var call = 0
            override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
                call++
                if (call == 1) return List(blocks.size) { "OK-$it" }
                throw AiException("HTTP 500: batch gagal")
            }
        }
        val failing = PageTranslationController(this, settingsStore, failingGateway, loader)
        failing.onTextBlocks(blocks)

        failing.translateText()
        advanceUntilIdle()

        val state = failing.state.value
        assertEquals("HTTP 500: batch gagal", state.error)
        assertEquals((0 until 40).toList(), state.translations!!.map { it.index })
        assertFalse(state.isLoading)
    }

    @Test fun restoreCancelsInFlightTranslation() = runTest {
        val controller = newController()
        val gate = CompletableDeferred<Unit>()
        gateway.pageGate = gate
        gateway.pageResult = listOf("Nanti")
        controller.onTextBlocks(listOf("Tunggu"))

        controller.translateText()
        advanceUntilIdle()
        assertTrue(controller.state.value.isLoading)

        controller.restore()
        gate.complete(Unit)
        advanceUntilIdle()

        assertNull(controller.state.value.translations)
        assertFalse(controller.state.value.isLoading)
        assertNull(controller.state.value.error)
    }

    @Test fun modeChangeCancelsInFlightTranslation() = runTest {
        val controller = newController()
        val gate = CompletableDeferred<Unit>()
        gateway.pageGate = gate
        gateway.pageResult = listOf("Nanti")
        controller.onTextBlocks(listOf("Tunggu"))

        controller.translateText()
        advanceUntilIdle()
        controller.setMode(PageTranslationMode.IMAGE)
        gate.complete(Unit)
        advanceUntilIdle()

        assertNull(controller.state.value.translations)
        assertFalse(controller.state.value.isLoading)
        assertEquals(PageTranslationMode.IMAGE, controller.state.value.mode)
    }

    @Test fun cacheSkipsGatewayAndSuppliesAllTranslations() = runTest {
        settingsStore.save(BrowserSettings(ai = AiSettings(targetLanguage = "id", styleInstruction = "santai")))
        val cache = TranslationCache()
        val blocks = listOf("Halo", "Dunia")
        cache.putText(cache.textKey("Halo", "id", "santai"), "Hello")
        cache.putText(cache.textKey("Dunia", "id", "santai"), "World")
        val controller = newController(cache)
        controller.onTextBlocks(blocks)

        controller.translateText()
        advanceUntilIdle()

        assertTrue(gateway.pageCalls.isEmpty())
        assertEquals(listOf("Hello", "World"), controller.state.value.translations!!.map { it.translated })
        assertNull(controller.state.value.error)
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun cacheOnlyRequestsMissingBlocksAndStoresNewResults() = runTest {
        settingsStore.save(BrowserSettings(ai = AiSettings(targetLanguage = "id", styleInstruction = "")))
        val cache = TranslationCache()
        cache.putText(cache.textKey("Halo", "id", ""), "Hello")
        gateway.pageResult = listOf("World")
        val controller = newController(cache)
        controller.onTextBlocks(listOf("Halo", "Dunia"))

        controller.translateText()
        advanceUntilIdle()

        assertEquals(listOf("Dunia"), gateway.pageCalls.single().second)
        val state = controller.state.value
        assertEquals(listOf(0, 1), state.translations!!.map { it.index })
        assertEquals("Hello", state.translations!![0].translated)
        assertEquals("World", state.translations!![1].translated)
        assertEquals("World", cache.getText(cache.textKey("Dunia", "id", "")))

        val secondGateway = FakeGateway()
        val second = PageTranslationController(this, settingsStore, secondGateway, loader, cache)
        second.onTextBlocks(listOf("Halo", "Dunia"))
        second.translateText()
        advanceUntilIdle()
        assertTrue(secondGateway.pageCalls.isEmpty())
        assertEquals(2, second.state.value.translations!!.size)
    }

    @Test fun autoTranslateDefaultsFromSettingsAndPersistsOnToggle() = runTest {
        settingsStore.save(BrowserSettings())
        val controller = newController()
        assertFalse(controller.state.value.autoTranslate)
        controller.setAutoTranslate(true)
        assertTrue(controller.state.value.autoTranslate)
        assertTrue(settingsStore.load().autoTranslatePages)
        controller.setAutoTranslate(false)
        assertFalse(settingsStore.load().autoTranslatePages)
        settingsStore.save(BrowserSettings())
    }

    @Test fun openPanelPreservesPersistedAutoTranslate() = runTest {
        settingsStore.save(BrowserSettings(autoTranslatePages = true))
        val controller = newController()
        controller.openPanel()
        assertTrue(controller.state.value.autoTranslate)
        assertEquals(PageTranslationMode.TEXT, controller.state.value.mode)
        settingsStore.save(BrowserSettings())
    }

    @Test fun autoTranslateStaysOnAcrossCyclesAndNewControllerInstances() = runTest {
        settingsStore.save(BrowserSettings())
        val controller = newController()
        assertFalse(controller.state.value.autoTranslate)

        controller.setAutoTranslate(true)
        controller.openPanel()
        assertTrue(controller.state.value.autoTranslate)
        controller.restore()
        assertTrue(controller.state.value.autoTranslate)
        controller.setMode(PageTranslationMode.IMAGE)
        assertTrue(controller.state.value.autoTranslate)
        controller.onTextBlocks(listOf("Halo"))
        assertTrue(controller.state.value.autoTranslate)
        controller.onImages(listOf(PageImage("https://s.test/a.png", 800, 1200)))
        assertTrue(controller.state.value.autoTranslate)

        // A fresh controller (app restart) starts from the persisted value.
        val restarted = PageTranslationController(this, settingsStore, gateway, loader)
        assertTrue(restarted.state.value.autoTranslate)

        restarted.setAutoTranslate(false)
        assertFalse(restarted.state.value.autoTranslate)
        assertFalse(settingsStore.load().autoTranslatePages)
        settingsStore.save(BrowserSettings())
    }

    @Test fun plainTextReaderThemeAndZoomState() = runTest {
        val controller = newController()
        assertFalse(controller.state.value.isPlainText)
        assertEquals("default", controller.state.value.readerTheme)
        assertEquals(100, controller.state.value.readerZoom)

        controller.onTextBlocks(listOf("Paragraf"), plainText = true)
        assertTrue(controller.state.value.isPlainText)
        controller.setReaderTheme("dark")
        controller.setReaderZoom(130)
        assertEquals("dark", controller.state.value.readerTheme)
        assertEquals(130, controller.state.value.readerZoom)

        controller.setReaderZoom(20)
        assertEquals(80, controller.state.value.readerZoom)
        controller.setReaderZoom(999)
        assertEquals(200, controller.state.value.readerZoom)
        controller.setReaderTheme("tidak-ada")
        assertEquals("default", controller.state.value.readerTheme)

        controller.onTextBlocks(listOf("Paragraf"), plainText = true)
        assertEquals("default", controller.state.value.readerTheme)
        assertEquals(200, controller.state.value.readerZoom)

        controller.setReaderTheme("sepia")
        controller.setReaderZoom(150)
        controller.onTextBlocks(listOf("Paragraf lain"), plainText = true)
        assertEquals("sepia", controller.state.value.readerTheme)
        assertEquals(150, controller.state.value.readerZoom)

        controller.onTextBlocks(listOf("Web"), plainText = false)
        assertFalse(controller.state.value.isPlainText)
    }
}
