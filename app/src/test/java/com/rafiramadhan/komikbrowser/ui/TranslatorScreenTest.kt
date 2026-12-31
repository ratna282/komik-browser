package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.translator.AiGateway
import com.rafiramadhan.komikbrowser.translator.BlockRect
import com.rafiramadhan.komikbrowser.translator.PickedImage
import com.rafiramadhan.komikbrowser.translator.TranslationBlock
import com.rafiramadhan.komikbrowser.translator.TranslatorController
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import com.rafiramadhan.komikbrowser.ui.translator.ComicOverlay
import com.rafiramadhan.komikbrowser.ui.translator.TranslatorScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TranslatorScreenTest {
    @get:Rule val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After fun tearDown() {
        scope.cancel()
    }

    private class FakeGateway(
        var text: String = "Halo dunia",
        var blocks: List<TranslationBlock> = emptyList(),
    ) : AiGateway {
        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()
        override suspend fun translateText(settings: AiSettings, text: String): String = this.text
        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = blocks

        override suspend fun testConnection(settings: AiSettings) = Unit
        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> =
            emptyList()
    }

    private fun newController(gateway: FakeGateway): TranslatorController =
        TranslatorController(scope, AppSettingsStore(InMemoryKeyValueStore()), gateway)

    @Test fun textModeTranslatesAndShowsResult() {
        val controller = newController(FakeGateway(text = "Halo dunia"))
        compose.setContent { KomikBrowserTheme { TranslatorScreen(controller, onOpenAiSettings = {}) } }

        compose.onNodeWithTag("translator-text-input").performTextInput("Halo")
        compose.onNodeWithTag("translator-text-button").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Halo dunia").assertExists()
    }

    @Test fun imageModeShowsEmptyMessageWhenNoBlocks() {
        val controller = newController(FakeGateway(blocks = emptyList()))
        controller.onImagePicked(PickedImage(byteArrayOf(1, 2, 3), "image/png", 100, 100))
        compose.setContent { KomikBrowserTheme { TranslatorScreen(controller, onOpenAiSettings = {}) } }

        compose.onNodeWithText("Gambar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("translator-image-button").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Tidak ada teks terdeteksi.").assertExists()
    }

    @Test fun imageModeListsTranslatedBlocks() {
        val gateway = FakeGateway(
            blocks = listOf(
                TranslationBlock(BlockRect(0f, 0f, 500f, 500f), "Halo", "Hello"),
            ),
        )
        val controller = newController(gateway)
        controller.onImagePicked(PickedImage(byteArrayOf(1, 2, 3), "image/png", 100, 100))
        compose.setContent { KomikBrowserTheme { TranslatorScreen(controller, onOpenAiSettings = {}) } }

        compose.onNodeWithText("Gambar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("translator-image-button").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Halo → Hello").assertExists()
    }

    @Test fun settingsActionCallsCallback() {
        var opened = false
        val controller = newController(FakeGateway())
        compose.setContent {
            KomikBrowserTheme { TranslatorScreen(controller, onOpenAiSettings = { opened = true }) }
        }

        compose.onNodeWithContentDescription("Pengaturan AI").performClick()
        compose.waitForIdle()

        assertTrue(opened)
    }

    @Test fun textModeCopyAndClearResultActions() {
        val controller = newController(FakeGateway(text = "Halo dunia"))
        compose.setContent { KomikBrowserTheme { TranslatorScreen(controller, onOpenAiSettings = {}) } }

        compose.onNodeWithTag("translator-text-input").performTextInput("Halo")
        compose.onNodeWithTag("translator-text-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("translator-text-result-card").assertExists()

        compose.onNodeWithTag("translator-copy-result").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("translator-copy-feedback").assertExists()

        compose.onNodeWithTag("translator-clear").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("translator-text-result").assertDoesNotExist()
        compose.onNodeWithTag("translator-text-input").assertExists()
    }

    @Test fun comicOverlayPressAndHoldShowsOriginalWithoutBubbles() {
        val image = ImageBitmap(10, 10)
        compose.setContent {
            KomikBrowserTheme {
                ComicOverlay(
                    image = image,
                    imageWidth = 1000,
                    imageHeight = 2000,
                    blocks = listOf(
                        TranslationBlock(BlockRect(0f, 0f, 500f, 500f), "Halo", "Hello"),
                    ),
                )
            }
        }

        compose.onNodeWithTag("translator-overlay-text").assertExists()
        compose.onNodeWithTag("comic-overlay").performTouchInput { down(center) }
        compose.waitForIdle()
        compose.onNodeWithTag("translator-overlay-text").assertDoesNotExist()
        compose.onNodeWithTag("comic-overlay").performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithTag("translator-overlay-text").assertExists()
    }

    @Test fun comicOverlayRendersTranslatedText() {
        val image = ImageBitmap(10, 10)
        compose.setContent {
            KomikBrowserTheme {
                ComicOverlay(
                    image = image,
                    imageWidth = 1000,
                    imageHeight = 2000,
                    blocks = listOf(
                        TranslationBlock(BlockRect(0f, 0f, 500f, 500f), "Halo", "Hello"),
                    ),
                )
            }
        }

        compose.onAllNodesWithTag("translator-overlay-text")[0].assertExists()
        compose.onNodeWithText("Hello").assertExists()
    }
}
