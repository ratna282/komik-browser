package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.translator.AiGateway
import com.rafiramadhan.komikbrowser.translator.TranslationBlock
import com.rafiramadhan.komikbrowser.translator.TranslatorController
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import com.rafiramadhan.komikbrowser.ui.translator.AiSettingsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val store = InMemoryKeyValueStore()
    private val settingsStore = AppSettingsStore(store)
    private var backCount = 0

    @After fun tearDown() {
        scope.cancel()
    }

    private class FakeGateway : AiGateway {
        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> =
            listOf("plan", "mimo-v2.5")

        override suspend fun translateText(settings: AiSettings, text: String): String = text
        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = emptyList()
    }

    private fun launch(): TranslatorController {
        settingsStore.save(
            BrowserSettings(
                searchEngineId = "bing",
                ai = AiSettings(
                    baseUrl = "https://ai.test/v1",
                    apiKey = "rahasia",
                    model = "plan",
                    targetLanguage = "Indonesia",
                    styleInstruction = "",
                ),
            ),
        )
        val controller = TranslatorController(scope, settingsStore, FakeGateway())
        compose.setContent {
            KomikBrowserTheme {
                AiSettingsScreen(controller = controller, onBack = { backCount++ })
            }
        }
        return controller
    }

    @Test fun savingStylePersistsAndNavigatesBack() {
        val controller = launch()

        compose.onNodeWithTag("ai-style").performScrollTo().performTextReplacement("bahasa gaul")
        compose.onNodeWithTag("ai-save").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("bahasa gaul", controller.state.value.ai.styleInstruction)
        assertEquals("bahasa gaul", settingsStore.load().ai.styleInstruction)
        assertEquals("rahasia", settingsStore.load().ai.apiKey)
        assertEquals("https://ai.test/v1", settingsStore.load().ai.baseUrl)
        assertEquals("bing", settingsStore.load().searchEngineId)
        assertEquals(1, backCount)
    }

    @Test fun invalidBaseUrlIsRejected() {
        val controller = launch()

        compose.onNodeWithTag("ai-base-url").performScrollTo().performTextReplacement("ftp://ai.test/v1")
        compose.onNodeWithTag("ai-save").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(0, backCount)
        assertEquals("https://ai.test/v1", controller.state.value.ai.baseUrl)
        compose.onNodeWithText("Base URL harus diawali http:// atau https://.").assertExists()
    }

    @Test fun blankApiKeyIsRejected() {
        val controller = launch()

        compose.onNodeWithTag("ai-api-key").performScrollTo().performTextReplacement("   ")
        compose.onNodeWithTag("ai-save").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(0, backCount)
        assertEquals("rahasia", controller.state.value.ai.apiKey)
        compose.onNodeWithText("API key wajib diisi.").assertExists()
    }

    @Test fun loadModelsShowsChipsAndSelectingChipFillsModelField() {
        val controller = launch()

        compose.onNodeWithTag("ai-load-models").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("mimo-v2.5").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("ai-save").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("mimo-v2.5", controller.state.value.ai.model)
        assertEquals("mimo-v2.5", settingsStore.load().ai.model)
        assertEquals(1, backCount)
    }
}
