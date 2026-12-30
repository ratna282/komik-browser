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
            loadingDuringPageCall = controller?.state?.value?.isLoading
            pageGate?.await()
            pageError?.let { throw it }
            return pageResult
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

    private fun TestScope.newController(): PageTranslationController =
        PageTranslationController(this, settingsStore, gateway, loader).also { gateway.controller = it }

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
}
