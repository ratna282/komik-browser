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
import org.junit.Assert.assertArrayEquals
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
class TranslatorControllerTest {
    private class ImageCall(
        val settings: AiSettings,
        val bytes: ByteArray,
        val mimeType: String,
        val width: Int,
        val height: Int,
    )

    private class FakeGateway : AiGateway {
        var textResult = "Hello"
        var imageResult: List<TranslationBlock> = emptyList()
        var modelsResult: List<String> = listOf("plan")
        var textError: Exception? = null
        var imageError: Exception? = null
        var modelsError: Exception? = null
        val textCalls = mutableListOf<String>()
        val imageCalls = mutableListOf<ImageCall>()
        val modelsCalls = mutableListOf<Pair<String, String>>()
        val modelsResults = ArrayDeque<List<String>>()
        val modelsGates = ArrayDeque<CompletableDeferred<Unit>>()
        val connectionCalls = mutableListOf<AiSettings>()
        var connectionError: Exception? = null
        var connectionDelayMs = 0L
        var onDelay: (Long) -> Unit = {}
        var controller: TranslatorController? = null
        var loadingDuringTextCall: Boolean? = null
        var loadingDuringImageCall: Boolean? = null

        override suspend fun testConnection(settings: AiSettings) {
            connectionCalls += settings
            onDelay(connectionDelayMs)
            connectionError?.let { throw it }
        }

        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> =
            emptyList()

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> {
            modelsCalls += baseUrl to apiKey
            val result = modelsResults.removeFirstOrNull() ?: modelsResult
            modelsGates.removeFirstOrNull()?.await()
            modelsError?.let { throw it }
            return result
        }

        override suspend fun translateText(settings: AiSettings, text: String): String {
            textCalls += text
            loadingDuringTextCall = controller?.state?.value?.isLoading
            textError?.let { throw it }
            return textResult
        }

        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> {
            imageCalls += ImageCall(settings, bytes, mimeType, width, height)
            loadingDuringImageCall = controller?.state?.value?.isLoading
            imageError?.let { throw it }
            return imageResult
        }
    }

    private val store = InMemoryKeyValueStore()
    private val settingsStore = AppSettingsStore(store)
    private val gateway = FakeGateway()

    private var now = 0L

    private fun TestScope.newController(): TranslatorController =
        TranslatorController(this, settingsStore, gateway, clockMs = { now }).also {
            gateway.controller = it
            gateway.onDelay = { delay -> now += delay }
        }

    @Test fun translateTextTrimsInputAndShowsLoading() = runTest {
        gateway.textResult = "Hello"
        val controller = newController()

        controller.translateText("  Halo  ")
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals("Hello", state.textResult)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(listOf("Halo"), gateway.textCalls)
        assertEquals(true, gateway.loadingDuringTextCall)
    }

    @Test fun translateTextRejectsBlankInputWithoutCallingGateway() = runTest {
        val controller = newController()

        controller.translateText("   ")
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals("Teks kosong.", state.error)
        assertFalse(state.isLoading)
        assertTrue(gateway.textCalls.isEmpty())
    }

    @Test fun translateTextSurfacesAiException() = runTest {
        gateway.textError = AiException("HTTP 401: invalid api key")
        val controller = newController()

        controller.translateText("Halo")
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals("HTTP 401: invalid api key", state.error)
        assertFalse(state.isLoading)
    }

    @Test fun setModeKeepsResultsOfEachMode() = runTest {
        gateway.textResult = "Halo dunia"
        gateway.imageResult = listOf(
            TranslationBlock(BlockRect(0f, 0f, 10f, 10f), "Halo", "Hello"),
        )
        val controller = newController()

        controller.translateText("Halo")
        advanceUntilIdle()
        controller.setMode(TranslationMode.IMAGE)
        controller.onImagePicked(PickedImage(byteArrayOf(1, 2), "image/png", 100, 200))
        controller.translateImage()
        advanceUntilIdle()

        assertEquals(TranslationMode.IMAGE, controller.state.value.mode)
        assertEquals("Halo dunia", controller.state.value.textResult)
        assertEquals(1, controller.state.value.blocks!!.size)

        controller.setMode(TranslationMode.TEXT)
        assertEquals(TranslationMode.TEXT, controller.state.value.mode)
        assertEquals("Halo dunia", controller.state.value.textResult)
        assertEquals("Hello", controller.state.value.blocks!!.single().translated)
    }

    @Test fun translateImageWithoutPickedImageShowsError() = runTest {
        val controller = newController()

        controller.translateImage()
        advanceUntilIdle()

        assertEquals("Pilih gambar dulu.", controller.state.value.error)
        assertFalse(controller.state.value.isLoading)
        assertTrue(gateway.imageCalls.isEmpty())
    }

    @Test fun translateImagePassesPickedImageDetailsToGateway() = runTest {
        val block = TranslationBlock(BlockRect(10f, 20f, 30f, 40f), "Halo", "Hello")
        gateway.imageResult = listOf(block)
        val controller = newController()
        val picked = PickedImage(byteArrayOf(5, 6, 7), "image/jpeg", 800, 1200)

        controller.onImagePicked(picked)
        controller.translateImage()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(listOf(block), state.blocks)
        assertNull(state.error)
        assertFalse(state.isLoading)
        assertEquals(1, gateway.imageCalls.size)
        val call = gateway.imageCalls.single()
        assertArrayEquals(byteArrayOf(5, 6, 7), call.bytes)
        assertEquals("image/jpeg", call.mimeType)
        assertEquals(800, call.width)
        assertEquals(1200, call.height)
        assertEquals(controller.state.value.ai, call.settings)
        assertEquals(true, gateway.loadingDuringImageCall)
    }

    @Test fun loadModelsFillsAvailableModelsAndSurfacesErrors() = runTest {
        gateway.modelsResult = listOf("plan", "mimo-v2.5")
        val controller = newController()

        controller.loadModels()
        advanceUntilIdle()

        assertEquals(listOf("plan", "mimo-v2.5"), controller.state.value.availableModels)
        assertNull(controller.state.value.error)
        assertEquals(controller.state.value.ai.baseUrl to controller.state.value.ai.apiKey, gateway.modelsCalls.single())

        gateway.modelsError = AiException("Gagal ambil model")
        controller.loadModels()
        advanceUntilIdle()

        assertEquals("Gagal ambil model", controller.state.value.error)
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun loadModelsUsesDraftEndpointInsteadOfSavedSettings() = runTest {
        settingsStore.save(BrowserSettings(ai = AiSettings(baseUrl = "http://A/v1", apiKey = "keyA")))
        val controller = newController()

        controller.loadModels("http://B/v1", "keyB")
        advanceUntilIdle()

        assertEquals("http://B/v1" to "keyB", gateway.modelsCalls.single())
        assertEquals("http://B/v1", controller.state.value.modelsBaseUrl)
        assertEquals(listOf("plan"), controller.state.value.availableModels)
        assertEquals("http://A/v1", settingsStore.state.value.ai.baseUrl)
    }

    @Test fun loadModelsClearsStaleModelsAndIgnoresOlderResponse() = runTest {
        val controller = newController()
        gateway.modelsResults.addLast(listOf("lama"))
        controller.loadModels("http://A/v1", "keyA")
        advanceUntilIdle()
        assertEquals(listOf("lama"), controller.state.value.availableModels)

        val olderGate = CompletableDeferred<Unit>()
        gateway.modelsResults.addLast(listOf("tengah"))
        gateway.modelsGates.addLast(olderGate)
        controller.loadModels("http://B/v1", "keyB")
        runCurrent()
        assertTrue("daftar lama harus langsung dikosongkan", controller.state.value.availableModels.isEmpty())
        assertNull(controller.state.value.modelsBaseUrl)

        gateway.modelsResults.addLast(listOf("baru"))
        controller.loadModels("http://C/v1", "keyC")
        advanceUntilIdle()
        assertEquals(listOf("baru"), controller.state.value.availableModels)
        assertEquals("http://C/v1", controller.state.value.modelsBaseUrl)
        assertFalse(controller.state.value.isLoading)

        olderGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("respons lama tidak boleh menimpa", listOf("baru"), controller.state.value.availableModels)
        assertEquals("http://C/v1", controller.state.value.modelsBaseUrl)
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun testConnectionSetsSuccessAndFailureState() = runTest {
        val controller = newController()
        val settings = AiSettings(
            baseUrl = "https://ai.test/v1",
            apiKey = "rahasia",
            model = "plan",
            targetLanguage = "Indonesia",
            styleInstruction = "",
        )

        now = 0L
        gateway.connectionDelayMs = 342L
        controller.testConnection(settings)
        advanceUntilIdle()

        assertEquals(listOf(settings), gateway.connectionCalls)
        assertTrue(controller.state.value.connectionOk)
        assertEquals("Model terhubung (342 ms).", controller.state.value.connectionMessage)
        assertEquals(342L, controller.state.value.connectionLatencyMs)
        assertFalse(controller.state.value.isTestingConnection)
        assertNull(controller.state.value.error)

        now = 0L
        gateway.connectionError = AiException("HTTP 401: invalid api key")
        gateway.connectionDelayMs = 185L
        controller.testConnection(settings.copy(apiKey = "salah"))
        advanceUntilIdle()

        assertFalse(controller.state.value.connectionOk)
        assertEquals("HTTP 401: invalid api key (185 ms)", controller.state.value.connectionMessage)
        assertEquals(185L, controller.state.value.connectionLatencyMs)
        assertFalse(controller.state.value.isTestingConnection)
    }

    @Test fun connectionLatencyUsesSecondsFormatAndResetsOnClearAndRetest() = runTest {
        val controller = newController()
        val settings = AiSettings(baseUrl = "https://ai.test/v1", apiKey = "rahasia", model = "plan")
        now = 0L
        gateway.connectionDelayMs = 1250L

        controller.testConnection(settings)
        advanceUntilIdle()
        assertEquals("Model terhubung (1,25 dtk).", controller.state.value.connectionMessage)

        controller.clearConnectionMessage()
        assertNull(controller.state.value.connectionMessage)
        assertNull(controller.state.value.connectionLatencyMs)

        now = 0L
        gateway.connectionDelayMs = 10L
        controller.testConnection(settings)
        advanceUntilIdle()
        assertEquals("Model terhubung (10 ms).", controller.state.value.connectionMessage)
        assertEquals(10L, controller.state.value.connectionLatencyMs)
    }

    @Test fun updateAiSettingsPersistsAndKeepsOtherSettings() = runTest {
        settingsStore.save(BrowserSettings(searchEngineId = "bing"))
        val next = AiSettings(
            baseUrl = "https://ai.test/v1",
            apiKey = "rahasia",
            model = "mimo",
            targetLanguage = "Inggris",
            styleInstruction = "bahasa gaul",
        )
        val controller = newController()

        controller.updateAiSettings(next)

        assertEquals(next, controller.state.value.ai)
        assertEquals(next, settingsStore.load().ai)
        assertEquals("bing", settingsStore.load().searchEngineId)
    }

    @Test fun changingBaseUrlOnSaveClearsLoadedModels() = runTest {
        val controller = newController()
        controller.updateAiSettings(copyControllerMockSettings(controller, baseUrl = "https://a.test/v1"))
        controller.loadModels()
        advanceUntilIdle()
        assertEquals("https://a.test/v1", controller.state.value.modelsBaseUrl)
        assertEquals(listOf("plan"), controller.state.value.availableModels)

        controller.updateAiSettings(copyControllerMockSettings(controller, baseUrl = "https://b.test/v1"))

        assertNull(controller.state.value.modelsBaseUrl)
        assertTrue(controller.state.value.availableModels.isEmpty())
    }

    private fun copyControllerMockSettings(controller: TranslatorController, baseUrl: String): AiSettings =
        controller.state.value.ai.copy(baseUrl = baseUrl)

    @Test fun clearErrorRemovesError() = runTest {
        gateway.textError = AiException("boom")
        val controller = newController()
        controller.translateText("Halo")
        advanceUntilIdle()
        assertEquals("boom", controller.state.value.error)

        controller.clearError()

        assertNull(controller.state.value.error)
    }
}
