package com.rafiramadhan.komikbrowser.settings

import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.rafiramadhan.komikbrowser.translator.AiGateway
import com.rafiramadhan.komikbrowser.translator.PageImageBytes
import com.rafiramadhan.komikbrowser.translator.PageImageLoader
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import com.rafiramadhan.komikbrowser.translator.TranslationBlock
import com.rafiramadhan.komikbrowser.translator.TranslatorController
import com.rafiramadhan.komikbrowser.ui.AppViewModel
import com.rafiramadhan.komikbrowser.ui.SettingsScreen
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsLiveUpdateTest {
    @get:Rule val compose = createComposeRule()

    private class PageGateway : AiGateway {
        val calls = mutableListOf<Pair<AiSettings, List<String>>>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()

        override suspend fun translateText(settings: AiSettings, text: String): String = text

        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = emptyList()

        override suspend fun testConnection(settings: AiSettings) = Unit

        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
            calls += settings to blocks
            gate?.await()
            return blocks.map { "T-$it" }
        }
    }

    private class NoopLoader : PageImageLoader(OkHttpClient()) {
        override suspend fun load(url: String, referer: String?, userAgent: String?, cookie: String?): PageImageBytes =
            error("tidak dipakai")
    }

    private class RecordingGateway : AiGateway {
        var textSettings: AiSettings? = null
        val models = mutableListOf<Pair<String, String>>()

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> {
            models += baseUrl to apiKey
            return listOf("plan")
        }

        override suspend fun translateText(settings: AiSettings, text: String): String {
            textSettings = settings
            return "EN-$text"
        }

        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = emptyList()

        override suspend fun testConnection(settings: AiSettings) = Unit

        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> =
            blocks.map { "EN-$it" }
    }

    @Test fun aiModelChangeIsVisibleImmediatelyInSettingsScreenStoreAndViewModel() {
        val store = InMemoryKeyValueStore()
        AppSettingsStore(store).save(BrowserSettings(ai = AiSettings(apiKey = "rahasia", model = "plan")))
        val vm = AppViewModel(store)
        compose.setContent {
            KomikBrowserTheme {
                SettingsScreen(settings = vm.settings, onSearchEngineChange = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Aktif • plan").assertExists()

        compose.runOnIdle {
            vm.translatorController.updateAiSettings(vm.settingsStore.load().ai.copy(model = "glm-5.3"))
        }
        compose.waitForIdle()

        assertEquals("glm-5.3", vm.settingsStore.state.value.ai.model)
        assertEquals("glm-5.3", vm.settings.ai.model)
        compose.onNodeWithText("Aktif • glm-5.3").assertExists()

        compose.runOnIdle { vm.updateSettings { it.copy(showTabStrip = true) } }
        compose.waitForIdle()
        assertEquals("glm-5.3", vm.settings.ai.model)
        assertTrue(vm.settings.showTabStrip)
    }

    @Test fun pageTranslationControllerSeesNewModelPerChunkAndAiConfiguredFlips() = runTest {
        val store = AppSettingsStore(InMemoryKeyValueStore())
        store.update { it.copy(ai = AiSettings(apiKey = "", model = "plan")) }
        val gateway = PageGateway()
        val gate = CompletableDeferred<Unit>()
        gateway.gate = gate
        val controller = PageTranslationController(this, store, gateway, NoopLoader())
        assertFalse(controller.state.value.aiConfigured)

        controller.onTextBlocks((0 until 45).map { "B$it" })
        controller.translateText()
        runCurrent()
        assertEquals(1, gateway.calls.size)
        assertEquals("plan", gateway.calls[0].first.model)

        store.update { it.copy(ai = it.ai.copy(apiKey = "key", model = "glm-5.3")) }
        runCurrent()
        assertTrue(controller.state.value.aiConfigured)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(2, gateway.calls.size)
        assertEquals("glm-5.3", gateway.calls[1].first.model)
        assertEquals("key", gateway.calls[1].first.apiKey)
    }

    @Test fun setAutoTranslateAndSetModeReflectInViewModelSettingsImmediately() {
        val vm = AppViewModel(InMemoryKeyValueStore())
        vm.pageTranslatorController.setAutoTranslate(true)
        vm.pageTranslatorController.setMode(PageTranslationMode.ALL)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue(vm.settings.autoTranslatePages)
        assertEquals("ALL", vm.settings.translationMode)
        assertTrue(vm.settingsStore.state.value.autoTranslatePages)
        assertEquals("ALL", vm.settingsStore.state.value.translationMode)
    }

    @Test fun translatorControllerStateAiUpdatesWhenStoreChangesExternally() = runTest {
        val store = AppSettingsStore(InMemoryKeyValueStore())
        val gateway = RecordingGateway()
        val controller = TranslatorController(this, store, gateway)

        store.update { it.copy(ai = it.ai.copy(apiKey = "key", model = "glm-5.3")) }
        advanceUntilIdle()
        assertEquals("glm-5.3", controller.state.value.ai.model)

        controller.translateText("Halo")
        advanceUntilIdle()
        assertEquals("glm-5.3", gateway.textSettings?.model)
        assertEquals("key", gateway.textSettings?.apiKey)
    }
}
