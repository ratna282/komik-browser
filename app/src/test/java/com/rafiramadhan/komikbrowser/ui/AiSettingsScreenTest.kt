package com.rafiramadhan.komikbrowser.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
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
    private var reopen: () -> Unit = {}

    @After fun tearDown() {
        scope.cancel()
    }

    private val gateway = FakeGateway()

    private class FakeGateway : AiGateway {
        var testError: Exception? = null
        var testedSettings: AiSettings? = null
        val modelsCalls = mutableListOf<Pair<String, String>>()

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> {
            modelsCalls += baseUrl to apiKey
            return listOf("plan", "mimo-v2.5")
        }

        override suspend fun translateText(settings: AiSettings, text: String): String = text
        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = emptyList()

        override suspend fun testConnection(settings: AiSettings) {
            testedSettings = settings
            testError?.let { throw it }
        }

        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> =
            emptyList()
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
        val controller = TranslatorController(scope, settingsStore, gateway)
        var generation by mutableIntStateOf(0)
        reopen = { generation++ }
        compose.setContent {
            KomikBrowserTheme {
                key(generation) {
                    AiSettingsScreen(controller = controller, onBack = { backCount++ })
                }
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

    @Test fun testConnectionUsesFormValuesAndShowsSuccess() {
        launch()

        compose.onNodeWithTag("ai-base-url").performScrollTo().performTextReplacement("https://baru.test/v1")
        compose.onNodeWithTag("ai-model").performScrollTo().performTextReplacement("mimo-v2.5")
        compose.onNodeWithTag("ai-test-connection").performScrollTo().performClick()
        compose.waitForIdle()

        val tested = gateway.testedSettings
        assertEquals("https://baru.test/v1", tested?.baseUrl)
        assertEquals("rahasia", tested?.apiKey)
        assertEquals("mimo-v2.5", tested?.model)
        compose.onNodeWithText("Model terhubung", substring = true).assertExists()
    }

    @Test fun testConnectionFailureShowsError() {
        gateway.testError = com.rafiramadhan.komikbrowser.translator.AiException("HTTP 401: invalid api key")
        launch()

        compose.onNodeWithTag("ai-test-connection").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("HTTP 401: invalid api key", substring = true).assertExists()
    }

    @Test fun validationFailureClearsPreviousConnectionSuccess() {
        launch()

        compose.onNodeWithTag("ai-test-connection").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Model terhubung", substring = true).assertExists()

        compose.onNodeWithTag("ai-model").performScrollTo().performTextReplacement("  ")
        compose.onNodeWithTag("ai-test-connection").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Model wajib diisi.").assertExists()
        compose.onNodeWithText("Model terhubung", substring = true).assertDoesNotExist()
    }

    @Test fun testConnectionRejectsBlankModelWithoutCallingGateway() {
        launch()

        compose.onNodeWithTag("ai-model").performScrollTo().performTextReplacement("  ")
        compose.onNodeWithTag("ai-test-connection").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(null, gateway.testedSettings)
        compose.onNodeWithText("Model wajib diisi.").assertExists()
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

    @Test fun loadModelsUsesEditedEndpointFields() {
        launch()

        compose.onNodeWithTag("ai-base-url").performScrollTo().performTextReplacement("https://draft.test/v1")
        compose.onNodeWithTag("ai-api-key").performScrollTo().performTextReplacement("key-draft")
        compose.onNodeWithTag("ai-load-models").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("https://draft.test/v1" to "key-draft", gateway.modelsCalls.single())
        compose.onNodeWithText("mimo-v2.5").assertExists()

        compose.onNodeWithTag("ai-base-url").performScrollTo().performTextReplacement("https://lain.test/v1")
        compose.waitForIdle()
        compose.onNodeWithText("mimo-v2.5").assertDoesNotExist()
    }

    @Test fun reopeningAiSettingsShowsNewModel() {
        val controller = launch()

        compose.onNodeWithTag("ai-model").performScrollTo().performTextReplacement("glm-5.3")
        compose.onNodeWithTag("ai-save").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("glm-5.3", controller.state.value.ai.model)

        compose.runOnIdle { reopen() }
        compose.waitForIdle()
        compose.onNodeWithTag("ai-model").assertTextContains("glm-5.3")
    }
}
