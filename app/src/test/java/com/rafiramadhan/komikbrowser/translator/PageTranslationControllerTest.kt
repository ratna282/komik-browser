package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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
        cache.putText(cache.textKey("Halo", "id", "santai", "plan", TranslationCache.PROMPT_VERSION), "Hello")
        cache.putText(cache.textKey("Dunia", "id", "santai", "plan", TranslationCache.PROMPT_VERSION), "World")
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
        cache.putText(cache.textKey("Halo", "id", "", "plan", TranslationCache.PROMPT_VERSION), "Hello")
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
        assertEquals("World", cache.getText(cache.textKey("Dunia", "id", "", "plan", TranslationCache.PROMPT_VERSION)))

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

    @Test fun preferencesPersistAcrossControllerInstances() = runTest {
        val first = newController()
        assertEquals(PageTranslationMode.TEXT, first.state.value.mode)
        assertTrue(first.state.value.visibleOnly)
        assertEquals(2, first.state.value.imageConcurrency)

        first.setMode(PageTranslationMode.ALL)
        first.setVisibleOnly(false)
        first.setReaderTheme("sepia")
        first.setReaderZoom(150)
        first.setImageConcurrency(1)

        val second = newController()
        assertEquals(PageTranslationMode.ALL, second.state.value.mode)
        assertFalse(second.state.value.visibleOnly)
        assertEquals("sepia", second.state.value.readerTheme)
        assertEquals(150, second.state.value.readerZoom)
        assertEquals(1, second.state.value.imageConcurrency)

        second.setImageConcurrency(9)
        assertEquals(2, second.state.value.imageConcurrency)
        second.setImageConcurrency(0)
        assertEquals(1, second.state.value.imageConcurrency)
    }

    @Test fun smartSetModeAllPreservesCompletedTextAndOnlyDropsLeavingPath() = runTest {
        gateway.pageResult = listOf("Terjemahan")
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        controller.translateText()
        advanceUntilIdle()
        val textBefore = controller.state.value.translations
        assertTrue(!textBefore.isNullOrEmpty())

        controller.setMode(PageTranslationMode.ALL)
        assertEquals(PageTranslationMode.ALL, controller.state.value.mode)
        assertEquals(textBefore, controller.state.value.translations)

        controller.setMode(PageTranslationMode.IMAGE)
        assertTrue(controller.state.value.translations.isNullOrEmpty())
        assertEquals(PageTranslationMode.IMAGE, controller.state.value.mode)
    }

    @Test fun attachOrOpenPanelDoesNotCancelRunningTranslation() = runTest {
        val gate = CompletableDeferred<Unit>()
        gateway.pageGate = gate
        gateway.pageResult = listOf("Selesai")
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        controller.translateText()
        runCurrent()
        assertTrue(controller.state.value.isLoading)

        controller.attachOrOpenPanel()
        assertTrue(controller.state.value.isLoading)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("Selesai", controller.state.value.translations?.single()?.translated)
        assertFalse(controller.state.value.isLoading)

        controller.restartTranslation()
        assertTrue(controller.state.value.translations.isNullOrEmpty())
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun restoreBlocksAutoOnlyForCurrentLoadWhenAutoOn() = runTest {
        val controller = newController()
        controller.setAutoTranslate(true)
        controller.restore()
        assertTrue(controller.state.value.restoredForCurrentLoad)
        controller.clearRestoredForCurrentLoad()
        assertFalse(controller.state.value.restoredForCurrentLoad)

        controller.setAutoTranslate(false)
        controller.restore()
        assertFalse(controller.state.value.restoredForCurrentLoad)
    }

    @Test fun uiAttributeAndTitleOptionsPersist() = runTest {
        val first = newController()
        assertFalse(first.state.value.includeUiAttributes)
        assertTrue(first.state.value.translateTitle)
        first.setIncludeUiAttributes(true)
        first.setTranslateTitle(false)
        val second = newController()
        assertTrue(second.state.value.includeUiAttributes)
        assertFalse(second.state.value.translateTitle)
    }

    @Test fun shouldAutoTranslateAndMismatchHint() {
        assertTrue(PageTranslationController.shouldAutoTranslate("https://komik.test/ch1"))
        assertTrue(PageTranslationController.shouldAutoTranslate("http://komik.test/ch1"))
        assertTrue(PageTranslationController.shouldAutoTranslate("txt://lokal/abc"))
        assertTrue(PageTranslationController.shouldAutoTranslate("file:///sdcard/a.html"))
        assertTrue(PageTranslationController.shouldAutoTranslate("content://media/1"))
        assertFalse(PageTranslationController.shouldAutoTranslate(null))
        assertFalse(PageTranslationController.shouldAutoTranslate(""))
        assertFalse(PageTranslationController.shouldAutoTranslate("about:blank"))

        assertEquals(
            "Halaman teks: beralih ke mode Teks untuk menerjemahkan.",
            PageTranslationController.mismatchHint(PageTranslationMode.IMAGE, isPlainText = true, hasImages = false, hasText = true),
        )
        assertEquals(
            "Halaman komik bergambar: beralih ke mode Gambar untuk menerjemahkan.",
            PageTranslationController.mismatchHint(PageTranslationMode.TEXT, isPlainText = false, hasImages = true, hasText = false),
        )
        assertNull(PageTranslationController.mismatchHint(PageTranslationMode.ALL, false, true, true))
    }

    @Test fun globalSemaphoreLimitsImageWorkersAcrossControllers() = runTest {
        val active = java.util.concurrent.atomic.AtomicInteger(0)
        val maxActive = java.util.concurrent.atomic.AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val detector = ImageTextDetector { _, _, _, _, _ ->
            val now = active.incrementAndGet()
            maxActive.updateAndGet { maxOf(it, now) }
            gate.await()
            active.decrementAndGet()
            ImageTextResult(false, emptyList())
        }
        val bytes = run {
            val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(android.graphics.Color.BLACK)
            val paint = android.graphics.Paint().apply { color = android.graphics.Color.WHITE }
            canvas.drawRect(0f, 0f, 32f, 32f, paint)
            canvas.drawRect(32f, 32f, 64f, 64f, paint)
            java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        loader.result = PageImageBytes(bytes, "image/png")
        val a = PageTranslationController(this, settingsStore, gateway, loader, null, detector)
        val b = PageTranslationController(this, settingsStore, gateway, loader, null, detector)
        val images = (0 until 4).map { PageImage("https://img.test/$it.png", 64, 64, true) }
        a.onImages(images)
        b.onImages(images)
        a.translateAllImages()
        b.translateAllImages()
        runCurrent()
        assertEquals(2, active.get())
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, maxActive.get())
        assertEquals(ImageItemStatus.NO_TEXT, a.state.value.imageItems.first().status)
        assertEquals(ImageItemStatus.NO_TEXT, b.state.value.imageItems.first().status)
    }

    @Test fun adaptiveChunkSplitRetriesOnceWhenJsonIsInvalid() = runTest {
        val calls = mutableListOf<List<String>>()
        val gateway = object : AiGateway by gateway {
            override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
                calls += blocks
                if (blocks.size > 2) throw AiException(PageTranslationController.INVALID_RESPONSE_MESSAGE)
                return blocks.map { "T-$it" }
            }
        }
        val controller = PageTranslationController(this, settingsStore, gateway, loader)
        controller.onTextBlocks(listOf("A", "B", "C", "D"))
        controller.translateText()
        advanceUntilIdle()

        assertEquals(listOf(4, 2, 2), calls.map { it.size })
        val state = controller.state.value
        assertEquals(listOf("T-A", "T-B", "T-C", "T-D"), state.translations!!.map { it.translated })
        assertNull(state.error)
        assertEquals(0, state.textWarnings)
    }

    @Test fun failedMiddleChunkRecordsWarningAndContinuesRemainingChunks() = runTest {
        var call = 0
        val gateway = object : AiGateway by gateway {
            override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
                call++
                if (call == 2) throw AiException("HTTP 500: chunk rusak")
                return blocks.map { "OK-$it" }
            }
        }
        val controller = PageTranslationController(this, settingsStore, gateway, loader)
        val blocks = (0 until 85).map { "B$it" }
        controller.onTextBlocks(blocks)
        controller.translateText()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(3, call)
        assertEquals(1, state.textWarnings)
        assertEquals("HTTP 500: chunk rusak", state.error)
        val translated = state.translations!!.associate { it.index to it.translated }
        assertEquals(45, translated.size)
        assertEquals("OK-B0", translated[0])
        assertEquals("OK-B84", translated[84])
        assertNull(translated[40])
        assertFalse(state.isLoading)
    }

    @Test fun translateAgainBypassesCacheAndRefreshesStoredValue() = runTest {
        settingsStore.save(BrowserSettings(ai = AiSettings(targetLanguage = "id", styleInstruction = "")))
        val cache = TranslationCache()
        val key = cache.textKey("Halo", "id", "", "plan", TranslationCache.PROMPT_VERSION)
        cache.putText(key, "Lama")
        gateway.pageResult = listOf("Baru")
        val controller = newController(cache)
        controller.onTextBlocks(listOf("Halo"))

        controller.translateText(bypassCache = true)
        advanceUntilIdle()

        assertEquals(1, gateway.pageCalls.size)
        assertEquals("Baru", controller.state.value.translations!!.single().translated)
        assertEquals("Baru", cache.getText(key))
    }

    @Test fun clearCacheEmptiesEntriesAndPeekKeepsTranslations() = runTest {
        val cache = TranslationCache()
        gateway.pageResult = listOf("Hello")
        val controller = newController(cache)
        controller.onTextBlocks(listOf("Halo"))
        controller.translateText()
        advanceUntilIdle()
        assertEquals(1, controller.state.value.cacheEntryCount)

        controller.togglePeekOriginal()
        assertTrue(controller.state.value.peekOriginal)
        assertEquals("Hello", controller.state.value.translations!!.single().translated)

        controller.clearCache()
        assertEquals(0, cache.entryCount())
        assertEquals(0, controller.state.value.cacheEntryCount)
        assertEquals("Hello", controller.state.value.translations!!.single().translated)
    }

    @Test fun pausingTabCancelsRunningWorkAndStoresFlag() = runTest {
        gateway.pageGate = CompletableDeferred()
        gateway.pageResult = listOf("Halo!")
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        controller.translateText()
        runCurrent()
        assertTrue(controller.state.value.isLoading)

        controller.setTabPaused(true)
        advanceUntilIdle()
        val state = controller.state.value
        assertTrue(state.tabPaused)
        assertFalse(state.isLoading)
        controller.setTabPaused(false)
        assertFalse(controller.state.value.tabPaused)
        gateway.pageGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals("Halo!", controller.state.value.translations!!.single().translated)
    }

    @Test fun appendPassGrowsTotalChunksWithoutRetranslatingEarlierBatches() = runTest {
        val controller = newController()
        val gen = controller.beginLoad(ScanTrigger.MANUAL, "https://x/ch1")
        val first = (0 until 100).map { ScannedTextBlock(it, "Blok $it") }
        gateway.pageResults.add(List(40) { "EN-$it" })
        gateway.pageResults.add(List(40) { "EN-${it + 40}" })
        gateway.pageResults.add(List(20) { "EN-${it + 80}" })
        assertEquals(100, controller.appendScannedBlocks(gen, first, ScanTrigger.PAGE_FINISHED, "https://x/ch1"))
        advanceUntilIdle()
        assertEquals(3, gateway.pageCalls.size)
        assertEquals(3, controller.state.value.progressTotal)
        assertEquals(3, controller.state.value.progressChunk)

        val second = (100 until 165).map { ScannedTextBlock(it, "Blok $it") }
        gateway.pageResults.add(List(40) { "EN-${it + 100}" })
        gateway.pageResults.add(List(25) { "EN-${it + 140}" })
        assertEquals(65, controller.appendScannedBlocks(gen, second, ScanTrigger.DOM_SETTLE, "https://x/ch1"))
        advanceUntilIdle()

        assertEquals(5, gateway.pageCalls.size)
        assertEquals((100 until 140).map { "Blok $it" }, gateway.pageCalls[3].second)
        assertEquals((140 until 165).map { "Blok $it" }, gateway.pageCalls[4].second)
        val state = controller.state.value
        assertEquals(5, state.progressTotal)
        assertEquals(5, state.progressChunk)
        assertEquals((0 until 165).toList(), state.translations!!.map { it.index })
        assertEquals("EN-164", state.translations!!.last().translated)
        assertNull(state.error)
        assertFalse(state.isLoading)
    }

    @Test fun appendWithNoBlocksMakesZeroGatewayCalls() = runTest {
        val controller = newController()
        val gen = controller.beginLoad(ScanTrigger.MANUAL, "https://x/a")
        assertEquals(0, controller.appendScannedBlocks(gen, emptyList()))
        advanceUntilIdle()
        assertTrue(gateway.pageCalls.isEmpty())
        assertEquals(0, controller.state.value.progressTotal)
    }

    @Test fun appendRejectsStaleGenerationAndNonContiguousIds() = runTest {
        val controller = newController()
        val gen = controller.beginLoad(ScanTrigger.MANUAL, "https://x/a")
        assertEquals(0, controller.appendScannedBlocks(gen + 1, listOf(ScannedTextBlock(0, "A"))))
        assertEquals(-1, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(0, "A"), ScannedTextBlock(2, "C"))))
        assertEquals(-1, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(1, "B"))))
        assertTrue(controller.state.value.textBlocks.isEmpty())
        gateway.pageResults.add(listOf("A", "B"))
        assertEquals(2, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(0, "A"), ScannedTextBlock(1, "B"))))
        advanceUntilIdle()
        assertEquals(listOf("A", "B"), controller.state.value.textBlocks)
        assertEquals(2, controller.state.value.translations!!.size)
    }

    @Test fun failedChunkDoesNotStopLaterChunksAndRetryOnlyResendsFailedChunk() = runTest {
        var call = 0
        val requests = mutableListOf<List<String>>()
        val gw = object : AiGateway by gateway {
            override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
                call++
                requests += blocks
                if (call == 2) throw AiException("HTTP 500: chunk 2")
                return blocks.map { "OK-$it" }
            }
        }
        val controller = PageTranslationController(this, settingsStore, gw, loader)
        val gen = controller.beginLoad(ScanTrigger.MANUAL, "https://x/a")
        val blocks = (0 until 120).map { ScannedTextBlock(it, "B$it") }
        controller.appendScannedBlocks(gen, blocks)
        advanceUntilIdle()

        var state = controller.state.value
        assertEquals(3, requests.size)
        assertEquals(1, state.failedChunks)
        assertEquals(1, state.textWarnings)
        assertEquals("HTTP 500: chunk 2", state.error)
        assertEquals(80, state.translations!!.size)
        assertFalse(state.translations!!.any { it.index in 40..79 })

        controller.retryFailedTextChunks()
        advanceUntilIdle()

        state = controller.state.value
        assertEquals(4, requests.size)
        assertEquals((40 until 80).map { "B$it" }, requests[3])
        assertEquals(0, state.failedChunks)
        assertEquals(0, state.textWarnings)
        assertNull(state.error)
        assertEquals((0 until 120).toList(), state.translations!!.map { it.index })
        assertFalse(state.isLoading)
    }

    @Test fun appendDoesNotInvalidateInFlightChunkAndRestoreBlocksAppend() = runTest {
        val controller = newController()
        controller.setAutoTranslate(true)
        val gen = controller.beginLoad(ScanTrigger.PAGE_FINISHED, "https://x/ch1")
        gateway.pageGate = CompletableDeferred()
        gateway.pageResults.add(listOf("A-EN"))
        gateway.pageResults.add(listOf("B-EN"))
        assertEquals(1, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(0, "A"))))
        runCurrent()
        assertTrue(controller.state.value.isLoading)
        assertEquals(1, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(1, "B"))))
        gateway.pageGate!!.complete(Unit)
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(2, state.translations!!.size)
        assertEquals(listOf("A-EN", "B-EN"), state.translations!!.map { it.translated })
        assertEquals(2, gateway.pageCalls.size)

        controller.restore()
        assertTrue(controller.state.value.restoredForCurrentLoad)
        assertEquals(0, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(2, "C"))))

        val gen2 = controller.beginLoad(ScanTrigger.NEXT_CHAPTER, "https://x/ch2")
        assertFalse(controller.state.value.restoredForCurrentLoad)
        assertEquals(1, controller.appendScannedBlocks(gen2, listOf(ScannedTextBlock(0, "C"))))
    }

    @Test fun cachedChunksCompleteWithoutGatewayCallAndGrowProgress() = runTest {
        val cache = TranslationCache()
        cache.putText(cache.textKey("Halo", "Indonesia", "", "plan", TranslationCache.PROMPT_VERSION), "Hello")
        cache.putText(cache.textKey("Dunia", "Indonesia", "", "plan", TranslationCache.PROMPT_VERSION), "World")
        val controller = newController(cache)
        val gen = controller.beginLoad(ScanTrigger.MANUAL, "https://x/a")
        controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(0, "Halo"), ScannedTextBlock(1, "Dunia")))
        advanceUntilIdle()

        val state = controller.state.value
        assertTrue(gateway.pageCalls.isEmpty())
        assertEquals(1, state.progressTotal)
        assertEquals(1, state.progressChunk)
        assertEquals(listOf("Hello", "World"), state.translations!!.map { it.translated })
        assertEquals(0, state.failedChunks)
        assertEquals(0, state.textWarnings)
        assertNull(state.error)
        assertEquals(2, state.sessionCacheHits)
        assertFalse(state.isLoading)
    }

    @Test fun beginLoadAndRestartPreserveTabPausedAndSessionCounters() = runTest {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        gateway.pageResult = listOf("Hello")
        controller.translateText()
        advanceUntilIdle()
        assertEquals(1, controller.state.value.sessionRequests)
        val cacheBefore = controller.state.value.sessionCacheHits

        controller.setTabPaused(true)
        val gen = controller.beginLoad(ScanTrigger.NEXT_CHAPTER, "https://x/ch2")
        var state = controller.state.value
        assertTrue(state.tabPaused)
        assertEquals(1, state.sessionRequests)
        assertEquals(cacheBefore, state.sessionCacheHits)
        assertFalse(state.isLoading)
        assertTrue(state.textBlocks.isEmpty())
        assertEquals(0, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(0, "Baru"))))

        controller.restartTranslation()
        state = controller.state.value
        assertTrue(state.tabPaused)
        assertEquals(1, state.sessionRequests)
        assertEquals(cacheBefore, state.sessionCacheHits)
    }

    @Test fun textWarningsResetsOnNewLoadAndAfterSuccessfulRetranslate() = runTest {
        val controller = newController()
        val gen = controller.beginLoad(ScanTrigger.MANUAL, "https://x/a")
        gateway.pageError = AiException("HTTP 500: rusak")
        controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(0, "Rusak")))
        advanceUntilIdle()
        assertEquals(1, controller.state.value.failedChunks)
        assertEquals(1, controller.state.value.textWarnings)

        controller.onTextBlocks(listOf("Bab baru"))
        var state = controller.state.value
        assertEquals(0, state.textWarnings)
        assertEquals(0, state.failedChunks)
        assertNull(state.error)

        gateway.pageError = null
        gateway.pageResult = listOf("New chapter")
        controller.translateText()
        advanceUntilIdle()
        state = controller.state.value
        assertEquals(0, state.textWarnings)
        assertEquals(0, state.failedChunks)
        assertNull(state.error)

        val genB = controller.beginLoad(ScanTrigger.NEXT_CHAPTER, "https://x/b")
        gateway.pageError = AiException("HTTP 500: lagi")
        controller.appendScannedBlocks(genB, listOf(ScannedTextBlock(0, "Lagi")))
        advanceUntilIdle()
        assertEquals(1, controller.state.value.failedChunks)

        val genC = controller.beginLoad(ScanTrigger.NEXT_CHAPTER, "https://x/c")
        assertNull(controller.state.value.error)
        assertEquals(0, controller.state.value.textWarnings)
        assertEquals(0, controller.state.value.failedChunks)
        gateway.pageError = null
        gateway.pageResult = listOf("Sukses")
        controller.appendScannedBlocks(genC, listOf(ScannedTextBlock(0, "Sukses")))
        advanceUntilIdle()
        state = controller.state.value
        assertEquals(0, state.textWarnings)
        assertEquals(0, state.failedChunks)
        assertNull(state.error)
    }

    @Test fun diagnosticsTrackTriggerStatsStopReasonAndCounts() = runTest {
        val controller = newController()
        val gen = controller.beginLoad(ScanTrigger.MANUAL, "https://x/a")
        controller.setScanningText(gen, true)
        gateway.pageResult = listOf("Halo!")
        controller.appendScannedBlocks(
            generation = gen,
            blocks = listOf(ScannedTextBlock(0, "Halo")),
            trigger = ScanTrigger.DOM_SETTLE,
            url = "https://x/a",
            stats = ScanStats(
                scanned = 10,
                skipped = mapOf("hidden" to 2),
                dirty = 1,
                replaced = 4,
                appliedTotal = 8,
                excludedChrome = 1,
            ),
        )
        controller.markScanStopped(gen, ScanStopReason.DONE)
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(gen, state.loadGeneration)
        assertFalse(state.isScanningText)
        val diag = state.scanDiagnostics!!
        assertEquals("https://x/a", diag.url)
        assertEquals(gen, diag.loadGeneration)
        assertEquals(ScanTrigger.DOM_SETTLE, diag.lastTrigger)
        assertEquals(10, diag.scannedNodes)
        assertEquals(2, diag.skipped["hidden"])
        assertEquals(1, diag.totalChunks)
        assertEquals(1, diag.completedChunks)
        assertEquals(0, diag.failedChunks)
        assertEquals(ScanStopReason.DONE, diag.stopReason)

        val gen2 = controller.beginLoad(ScanTrigger.NEXT_CHAPTER, "https://x/b")
        controller.setScanningText(gen, false)
        controller.markScanStopped(gen, ScanStopReason.ERROR)
        assertEquals(gen2, controller.state.value.loadGeneration)
        assertEquals(ScanTrigger.NEXT_CHAPTER, controller.state.value.scanDiagnostics!!.lastTrigger)
        assertEquals(0, controller.appendScannedBlocks(gen, listOf(ScannedTextBlock(0, "Basi"))))
    }

    @Test fun unpausingResumesInFlightChunkInsteadOfLosingIt() = runTest {
        gateway.pageGate = CompletableDeferred()
        gateway.pageResult = listOf("Halo!")
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        controller.translateText()
        runCurrent()
        assertTrue(controller.state.value.isLoading)

        controller.setTabPaused(true)
        advanceUntilIdle()
        assertFalse(controller.state.value.isLoading)
        controller.setTabPaused(false)
        runCurrent()
        assertTrue(controller.state.value.isLoading)
        gateway.pageGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals("Halo!", controller.state.value.translations!!.single().translated)
        assertEquals(1, controller.state.value.progressChunk)
        assertEquals(0, controller.state.value.failedChunks)
    }

    @Test fun restoreClearsFailedQueueAndWarnings() = runTest {
        gateway.pageError = AiException("HTTP 500")
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        controller.translateText()
        advanceUntilIdle()
        assertTrue(controller.state.value.failedChunks > 0)
        assertTrue(controller.state.value.textWarnings > 0)

        controller.restore()
        val state = controller.state.value
        assertEquals(0, state.failedChunks)
        assertEquals(0, state.textWarnings)
        assertFalse(state.isScanningText)
        assertNull(state.scanDiagnostics)
        val callsBefore = gateway.pageCalls.size
        gateway.pageError = null
        controller.retryFailedTextChunks()
        advanceUntilIdle()
        assertEquals(callsBefore, gateway.pageCalls.size)
    }

    @Test fun pausedTabRejectsManualTextAndImageStarts() = runTest {
        gateway.pageResult = listOf("Hello")
        gateway.imageResult = emptyList()
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        controller.onImages(listOf(PageImage("https://s.test/a.png", 800, 1200)))
        controller.setTabPaused(true)

        controller.translateText()
        controller.retryFailedTextChunks()
        controller.translateAllImages()

        advanceUntilIdle()
        assertEquals(0, gateway.pageCalls.size)
        assertFalse(controller.state.value.isLoading)
        assertFalse(controller.state.value.imageBatchRunning)
    }
}
