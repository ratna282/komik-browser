package com.rafiramadhan.komikbrowser.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.translator.AiException
import com.rafiramadhan.komikbrowser.translator.AiGateway
import com.rafiramadhan.komikbrowser.translator.BlockRect
import com.rafiramadhan.komikbrowser.translator.ImageItemStatus
import com.rafiramadhan.komikbrowser.translator.ImageTextResult
import com.rafiramadhan.komikbrowser.translator.PageImage
import com.rafiramadhan.komikbrowser.translator.PageImageBytes
import com.rafiramadhan.komikbrowser.translator.PageImageLoader
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import com.rafiramadhan.komikbrowser.translator.ScannedTextBlock
import com.rafiramadhan.komikbrowser.translator.ScanTrigger
import com.rafiramadhan.komikbrowser.translator.TranslationBlock
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import com.rafiramadhan.komikbrowser.ui.translator.PageTranslatorPanel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageTranslatorPanelTest {
    @get:Rule val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After fun tearDown() {
        scope.cancel()
    }

    private class FakeGateway : AiGateway {
        var pageResult: List<String?> = emptyList()
        var pageError: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var imageResult: List<TranslationBlock> = emptyList()

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()
        override suspend fun translateText(settings: AiSettings, text: String): String = text
        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = imageResult

        override suspend fun testConnection(settings: AiSettings) = Unit

        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
            val callIndex = pageCallIndex++
            gates.getOrNull(callIndex)?.await()
            gate?.await()
            pageError?.let { throw it }
            return pageResult
        }

        var gates: List<CompletableDeferred<Unit>> = emptyList()
        private var pageCallIndex = 0
        var imageGate: CompletableDeferred<Unit>? = null
        var detectCalls = 0

        override suspend fun detectImageText(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): ImageTextResult {
            detectCalls++
            imageGate?.await()
            return ImageTextResult(hasText = imageResult.isNotEmpty(), blocks = imageResult)
        }
    }

    private class FakeImageLoader : PageImageLoader(OkHttpClient()) {
        val result = PageImageBytes(pngBytes(), "image/png")
        val calls = mutableListOf<List<String?>>()

        override suspend fun load(
            url: String,
            referer: String?,
            userAgent: String?,
            cookie: String?,
        ): PageImageBytes {
            calls += listOf(url, referer, userAgent, cookie)
            return result
        }
    }

    private val gateway = FakeGateway()
    private val loader = FakeImageLoader()

    private fun newController(): PageTranslationController =
        PageTranslationController(
            scope,
            AppSettingsStore(InMemoryKeyValueStore()),
            gateway,
            loader,
        )

    private fun showPanel(
        controller: PageTranslationController,
        onClose: () -> Unit = {},
        onTranslatePrimary: () -> Unit = {
            when (controller.state.value.mode) {
                PageTranslationMode.TEXT -> controller.translateText()
                PageTranslationMode.IMAGE -> if (controller.state.value.visibleOnly) {
                    controller.translateVisibleImages()
                } else {
                    controller.translateAllImages()
                }
                PageTranslationMode.ALL -> {
                    controller.translateText()
                    if (controller.state.value.visibleOnly) {
                        controller.translateVisibleImages()
                    } else {
                        controller.translateAllImages()
                    }
                }
            }
        },
        onRestore: () -> Unit = { controller.restore() },
        onModeChange: (PageTranslationMode) -> Unit = { controller.setMode(it) },
        onThemeChange: (String) -> Unit = { controller.setReaderTheme(it) },
        onZoomChange: (Int) -> Unit = { controller.setReaderZoom(it) },
        onAutoToggleChange: (Boolean) -> Unit = { controller.setAutoTranslate(it) },
        onCancelImageBatch: () -> Unit = { controller.cancelImageBatch() },
        onToggleVisibleOnly: (Boolean) -> Unit = { controller.setVisibleOnly(it) },
        collapsed: Boolean = false,
        onToggleCollapsed: (Boolean) -> Unit = {},
        onRetryFailed: () -> Unit = { controller.retryFailedTextChunks() },
        onTranslateAgain: () -> Unit = { controller.translateText(bypassCache = true) },
        onRescanRemaining: () -> Unit = {},
    ) {
        compose.setContent {
            KomikBrowserTheme {
                PageTranslatorPanel(
                    controller = controller,
                    onClose = onClose,
                    onTranslatePrimary = onTranslatePrimary,
                    onRestore = onRestore,
                    onModeChange = onModeChange,
                    onThemeChange = onThemeChange,
                    onZoomChange = onZoomChange,
                    onAutoToggleChange = onAutoToggleChange,
                    onCancelImageBatch = onCancelImageBatch,
                    onToggleVisibleOnly = onToggleVisibleOnly,
                    collapsed = collapsed,
                    onToggleCollapsed = onToggleCollapsed,
                    onRetryFailed = onRetryFailed,
                    onTranslateAgain = onTranslateAgain,
                    onRescanRemaining = onRescanRemaining,
                )
            }
        }
    }

    @Test fun textModeWithoutBlocksShowsEmptyMessageAndDisablesTranslate() {
        val controller = newController()

        showPanel(controller)

        compose.onNodeWithTag("page-translator-title").assertExists()
        compose.onNodeWithText("Tidak ada teks terdeteksi di halaman.").assertExists()
        compose.onNodeWithTag("page-translator-translate").assertIsNotEnabled()
    }

    @Test fun textModeTranslatesShowsPairsAndRestoreButtonAfterApplied() {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo", "Dunia"))
        gateway.pageResult = listOf("Hello", "World")
        var restored = false

        showPanel(controller, onRestore = { restored = true; controller.restore() })
        compose.onNodeWithTag("page-translator-translate").performClick()
        compose.waitForIdle()

        // Results are applied on the page itself, not listed inside the panel.
        compose.onNodeWithTag("page-translator-result").assertDoesNotExist()
        compose.onNodeWithText("Halo → Hello").assertDoesNotExist()
        compose.onNodeWithTag("page-translator-restore").assertExists()

        compose.onNodeWithTag("page-translator-restore").performClick()
        compose.waitForIdle()

        assertTrue(restored)
        compose.onNodeWithTag("page-translator-restore").assertDoesNotExist()
    }

    @Test fun textModeShowsLoadingWhileWaitingAndErrorOnFailure() {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        val gate = CompletableDeferred<Unit>()
        gateway.gate = gate

        showPanel(controller)
        compose.onNodeWithTag("page-translator-translate").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("page-translator-loading").assertExists()
        compose.onNodeWithTag("page-translator-translate").assertIsNotEnabled()

        gateway.pageError = AiException("HTTP 500: error")
        compose.runOnIdle { gate.complete(Unit) }
        compose.waitForIdle()

        compose.onNodeWithTag("page-translator-loading").assertDoesNotExist()
        compose.onNodeWithText("HTTP 500: error").assertExists()
    }

    @Test fun imageModeWithoutImagesShowsEmptyMessage() {
        val controller = newController()
        controller.setMode(PageTranslationMode.IMAGE)

        showPanel(controller)

        compose.onNodeWithText("Tidak ada gambar di halaman.").assertExists()
    }

    @Test fun imageModeShowsCountAndToggleWithoutPerImageListOrPreview() {
        val controller = newController()
        controller.setMode(PageTranslationMode.IMAGE)
        controller.onImages(
            listOf(
                PageImage("https://s.test/a.png", 800, 1200),
                PageImage("https://s.test/b.png", 400, 400),
            ),
        )
        gateway.imageResult = listOf(TranslationBlock(BlockRect(0f, 0f, 100f, 100f), "Halo", "Hello"))

        showPanel(controller)

        compose.onNodeWithTag("page-translator-image-count").assertExists()
        compose.onNodeWithTag("page-translator-image-visible-toggle").assertExists()
        compose.onNodeWithTag("page-translator-translate").assertExists()
        compose.onNodeWithTag("page-translator-image-0").assertDoesNotExist()
        compose.onNodeWithTag("page-translator-image-1").assertDoesNotExist()
        compose.onNodeWithTag("page-translator-image-translate-all").assertDoesNotExist()
        compose.onNodeWithTag("page-translator-image-result").assertDoesNotExist()
        compose.onNodeWithTag("translator-overlay-text").assertDoesNotExist()
    }

    @Test fun closeAndModeButtonsInvokeCallbacks() {
        val controller = newController()
        var closed = false
        val modes = mutableListOf<PageTranslationMode>()

        showPanel(controller, onClose = { closed = true }, onModeChange = { modes += it })
        compose.onNodeWithTag("page-translator-close").performClick()
        compose.onNodeWithTag("page-translator-mode-image").performClick()
        compose.waitForIdle()

        assertTrue(closed)
        assertEquals(listOf(PageTranslationMode.IMAGE), modes)
    }

    @Test fun plainTextShowsReaderChipsThemesAndZoomControls() {
        val controller = newController()
        controller.onTextBlocks(listOf("Satu", "Dua"), plainText = true)
        compose.setContent {
            KomikBrowserTheme {
                PageTranslatorPanel(
                    controller = controller,
                    onClose = {},
                    onTranslatePrimary = { controller.translateText() },
                    onRestore = { controller.restore() },
                    onModeChange = { controller.setMode(it) },
                    onThemeChange = { controller.setReaderTheme(it) },
                    onZoomChange = { controller.setReaderZoom(it) },
                )
            }
        }

        compose.onNodeWithText(".txt").assertExists()
        compose.onNodeWithText("Halaman teks").assertExists()
        compose.onNodeWithTag("txt-theme-default").assertExists()
        compose.onNodeWithTag("txt-theme-sepia").performClick()
        compose.onNodeWithTag("txt-theme-dark").performClick()
        compose.waitForIdle()
        assertEquals("dark", controller.state.value.readerTheme)

        compose.onNodeWithTag("txt-zoom-in").performClick()
        compose.waitForIdle()
        assertEquals(110, controller.state.value.readerZoom)
        compose.onNodeWithText("110%").assertExists()
        compose.onNodeWithTag("txt-zoom-out").performClick()
        compose.waitForIdle()
        assertEquals(100, controller.state.value.readerZoom)
        compose.onNodeWithText("100%").assertExists()
    }

    @Test fun allModeShowsTextAndImageSections() {
        val controller = newController()
        controller.setMode(PageTranslationMode.ALL)
        controller.onTextBlocks(listOf("Halo"))
        controller.onImages(listOf(PageImage("https://s.test/a.png", 800, 1200)))

        showPanel(controller)
        compose.waitForIdle()

        compose.onNodeWithTag("page-translator-translate").assertExists()
        compose.onNodeWithTag("page-translator-image-visible-toggle").assertExists()
        compose.onNodeWithTag("page-translator-image-translate-all").assertDoesNotExist()
        compose.onNodeWithTag("page-translator-image-translate-visible").assertDoesNotExist()
        compose.onNodeWithTag("page-translator-image-0").assertDoesNotExist()
    }

    @Test fun imageBatchShowsCancelAndProgressAndDoneStatus() {
        val controller = newController()
        controller.setMode(PageTranslationMode.ALL)
        controller.onImages(
            listOf(
                PageImage("https://s.test/a.png", 800, 1200),
                PageImage("https://s.test/hidden.png", 800, 1200, visible = false),
            ),
        )
        val gate = CompletableDeferred<Unit>()
        gateway.imageGate = gate
        gateway.imageResult = listOf(TranslationBlock(BlockRect(10f, 20f, 30f, 40f), "Halo", "Hello"))
        showPanel(controller)
        compose.waitForIdle()

        compose.onNodeWithText("Hanya Terlihat: Ya").assertExists()
        compose.onNodeWithTag("page-translator-image-1").assertDoesNotExist()
        // Turn the visible-only filter off, then the single primary button
        // must start a batch over both images.
        compose.onNodeWithTag("page-translator-image-visible-toggle").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Hanya Terlihat: Tidak").assertExists()
        compose.onNodeWithTag("page-translator-translate").performClick()
        compose.waitForIdle()

        assertTrue(controller.state.value.imageBatchRunning)
        assertEquals(ImageItemStatus.TRANSLATING, controller.state.value.imageItems[0].status)
        compose.onNodeWithTag("page-translator-image-cancel").assertExists()
        compose.onNodeWithTag("page-translator-image-progress").assertExists()
        compose.onNodeWithText("Progres gambar: 0/2").assertExists()

        compose.onNodeWithTag("page-translator-image-cancel").performClick()
        compose.waitForIdle()
        assertTrue(!controller.state.value.imageBatchRunning)
        assertEquals(ImageItemStatus.PENDING, controller.state.value.imageItems[0].status)
        compose.onNodeWithTag("page-translator-image-cancel").assertDoesNotExist()
    }

    @Test fun autoSwitchInvokesCallbackAndReflectsState() {
        val controller = newController()
        var toggled: Boolean? = null
        showPanel(controller, onAutoToggleChange = { toggled = it; controller.setAutoTranslate(it) })

        compose.onNodeWithTag("page-translator-auto-toggle").performClick()
        compose.waitForIdle()

        assertEquals(true, toggled)
        assertTrue(controller.state.value.autoTranslate)
    }

    @Test fun collapsedShowsMiniBarWithRestoreAndExpand() {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        gateway.pageResult = listOf("Hello")
        var expanded = false

        showPanel(controller, collapsed = true, onToggleCollapsed = { expanded = !it })
        compose.onNodeWithTag("page-translator-mini-bar").assertExists()
        compose.onNodeWithTag("page-translator-title").assertDoesNotExist()
        compose.onNodeWithTag("page-translator-expand").performClick()
        compose.waitForIdle()
        assertTrue(expanded)
    }

    @Test fun autoOnKeepsModeAndVisibleOnlyActiveWithLabelAndMismatchHint() {
        val controller = newController()
        controller.onImages(listOf(PageImage("https://s.test/a.png", 800, 1200)))
        controller.setAutoTranslate(true)
        showPanel(controller)
        compose.waitForIdle()

        compose.onNodeWithText("Otomatis aktif: semua halaman (Mode: Teks)").assertExists()
        compose.onNodeWithTag("page-translator-mode-hint").assertExists()
        compose.onNodeWithTag("page-translator-mode-image").performClick()
        compose.waitForIdle()
        assertEquals(PageTranslationMode.IMAGE, controller.state.value.mode)
        compose.onNodeWithText("Otomatis aktif: semua halaman (Mode: Gambar)").assertExists()
        compose.onNodeWithTag("page-translator-image-visible-toggle").performClick()
        compose.waitForIdle()
        assertEquals(false, controller.state.value.visibleOnly)
        compose.onNodeWithTag("page-translator-switch-all").performClick()
        compose.waitForIdle()
        assertEquals(PageTranslationMode.ALL, controller.state.value.mode)
        compose.onNodeWithTag("page-translator-mode-hint").assertDoesNotExist()
    }

    @Test fun miniBarShowsCombinedProgressThrottleAndRetryFailed() {
        var calls = 0
        val throttled = PageTranslationController(
            scope = scope,
            settingsStore = AppSettingsStore(InMemoryKeyValueStore()),
            gateway = gateway,
            imageLoader = loader,
            detector = { _, _, _, _, _ ->
                calls++
                if (calls == 1) throw AiException("HTTP 429: too many requests", "HTTP_429")
                ImageTextResult(true, listOf(TranslationBlock(BlockRect(0f, 0f, 100f, 100f), "Halo", "Hello")))
            },
        )
        throttled.setMode(PageTranslationMode.IMAGE)
        throttled.onImages((0 until 3).map { PageImage("https://s.test/$it.png", 800, 1200) })
        throttled.translateAllImages()
        compose.waitForIdle()
        assertEquals(true, throttled.state.value.isThrottledToSingle)
        assertEquals(1, throttled.state.value.imageProgressFailed)

        showPanel(throttled, collapsed = true)
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-progress-summary").assertExists()
        compose.onNodeWithText("Limit API, melambat 1x").assertExists()
        compose.onNodeWithTag("page-translator-retry-failed").assertExists()
        compose.onNodeWithTag("page-translator-peek").assertExists()
    }

    @Test fun expandedPanelShowsParallelCacheTogglesAndStats() {
        val controller = newController()
        controller.setMode(PageTranslationMode.IMAGE)
        controller.onImages(listOf(PageImage("https://s.test/a.png", 800, 1200)))
        assertEquals(2, controller.state.value.imageConcurrency)
        var retranslated = false
        compose.setContent {
            KomikBrowserTheme {
                PageTranslatorPanel(
                    controller = controller,
                    onClose = {},
                    onRestore = { controller.restore() },
                    onModeChange = { controller.setMode(it) },
                    onTranslateAgain = { retranslated = true },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("page-translator-parallel-1").performClick()
        compose.waitForIdle()
        assertEquals(1, controller.state.value.imageConcurrency)
        compose.onNodeWithTag("page-translator-parallel-2").performClick()
        compose.waitForIdle()
        assertEquals(2, controller.state.value.imageConcurrency)

        compose.onNodeWithTag("page-translator-retranslate").performClick()
        compose.waitForIdle()
        assertTrue(retranslated)

        compose.onNodeWithTag("page-translator-clear-cache").assertExists()
        compose.onNodeWithTag("page-translator-skip-noncomic").performScrollTo().performClick()
        compose.onNodeWithTag("page-translator-include-attrs").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(false, controller.state.value.skipLikelyNonComic)
        assertEquals(true, controller.state.value.includeUiAttributes)

        compose.onNodeWithTag("page-translator-pause-tab").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(true, controller.state.value.tabPaused)
        compose.onNodeWithTag("page-translator-session-stats").assertExists()
    }

    @Test fun aiBannerShowsForMissingSettingsAndNonVisionModelName() {
        val missing = newController()
        showPanel(missing)
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-ai-banner").assertExists()

        val configured = PageTranslationController(
            scope,
            AppSettingsStore(InMemoryKeyValueStore()).also {
                it.save(
                    com.rafiramadhan.komikbrowser.settings.BrowserSettings(
                        ai = AiSettings(apiKey = "k", model = "text-only-model"),
                    ),
                )
            },
            gateway,
            loader,
        )
        // Panel membaca aiConfigured/nonVisionModel dari initialState controller.
        assertEquals(true, configured.state.value.nonVisionModel)
        assertEquals(true, configured.state.value.aiConfigured)
        assertEquals(false, missing.state.value.aiConfigured)
    }

    @Test fun peekOriginalKeepsResultsAndMiniBarActionsPresent() {
        val controller = newController()
        controller.setMode(PageTranslationMode.IMAGE)
        controller.onImages(listOf(PageImage("https://s.test/a.png", 800, 1200)))
        gateway.imageResult = listOf(TranslationBlock(BlockRect(0f, 0f, 100f, 100f), "Halo", "Hello"))
        controller.translateAllImages()
        compose.waitForIdle()
        assertEquals(ImageItemStatus.DONE, controller.state.value.imageItems.single().status)

        showPanel(controller)
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-peek").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(controller.state.value.peekOriginal)
        assertEquals(ImageItemStatus.DONE, controller.state.value.imageItems.single().status)
        assertEquals(1, controller.state.value.imageItems.single().blocks.size)
        compose.onNodeWithTag("page-translator-peek").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(false, controller.state.value.peekOriginal)
    }

    @Test fun dragHandleAndCollapseButtonCollapsePanel() {
        val controller = newController()
        val collapsedStates = mutableListOf<Boolean>()

        showPanel(controller, onToggleCollapsed = { collapsedStates += it })
        compose.onNodeWithTag("page-translator-status-badge", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Siap").assertExists()

        compose.onNodeWithTag("page-translator-drag-handle").performTouchInput {
            swipeDown(startY = top, endY = bottom + 60f, durationMillis = 200)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-collapse").performClick()
        compose.waitForIdle()

        assertEquals(listOf(true, true), collapsedStates)
    }

    @Test fun miniBarStatusTapExpandsPanel() {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        var expanded = false

        showPanel(controller, collapsed = true, onToggleCollapsed = { expanded = !it })
        compose.onNodeWithTag("page-translator-mini-bar").assertExists()
        compose.onNodeWithTag("page-translator-status-area").performClick()
        compose.waitForIdle()

        assertTrue(expanded)
    }

    @Test fun rescanRemainingButtonInvokesCallbackAndHasTag() {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo", "Dunia"))
        var rescanned = 0

        showPanel(controller, onRescanRemaining = { rescanned++ })
        compose.waitForIdle()

        compose.onNodeWithTag("page-translator-rescan-remaining").performScrollTo().assertExists()
        compose.onNodeWithText("Pindai Ulang Sisa").assertExists()
        compose.onNodeWithTag("page-translator-rescan-remaining").performClick()
        compose.waitForIdle()
        assertEquals(1, rescanned)
    }

    @Test fun rescanRemainingDisabledWhileScanningText() {
        val controller = newController()
        controller.setAutoTranslate(true)
        val gen = controller.beginLoad(ScanTrigger.PAGE_FINISHED, "https://s.test/ch1")
        controller.setScanningText(gen, true)

        showPanel(controller)
        compose.waitForIdle()

        compose.onNodeWithTag("page-translator-rescan-remaining").performScrollTo().assertIsNotEnabled()
    }

    @Test fun scanSummaryShowsBlockBatchFailedCounts() {
        val controller = newController()
        gateway.pageResult = List(142) { "Terjemahan $it" }
        val gen = controller.beginLoad(ScanTrigger.PAGE_FINISHED, "https://s.test/ch1")
        val blocks = List(142) { ScannedTextBlock(it, "b".repeat(120)) }
        controller.appendScannedBlocks(gen, blocks, ScanTrigger.DOM_SETTLE, "https://s.test/ch1")
        assertEquals(142, controller.state.value.textBlocks.size)
        assertEquals(5, controller.state.value.progressTotal)
        assertEquals(0, controller.state.value.failedChunks)

        showPanel(controller)
        compose.waitForIdle()

        compose.onNodeWithTag("page-translator-scan-summary", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("page-translator-scan-summary", useUnmergedTree = true)
            .assertTextEquals("142 blok • 5 batch • 0 gagal")
    }

    @Test fun miniBarShowsScanningNewTextAndLiveBatchTotals() {
        val controller = newController()
        val gen = controller.beginLoad(ScanTrigger.PAGE_FINISHED, "https://s.test/ch1")
        controller.setScanningText(gen, true)

        showPanel(controller, collapsed = true)
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-status-text", useUnmergedTree = true)
            .assertTextEquals("Memindai teks baru…")

        val firstDone = CompletableDeferred<Unit>().apply { complete(Unit) }
        gateway.gates = listOf(firstDone, CompletableDeferred(), CompletableDeferred())
        gateway.pageResult = listOf("A", "B", "C")
        val blocks = List(3) { ScannedTextBlock(it, "x".repeat(3600)) }
        controller.appendScannedBlocks(gen, blocks, ScanTrigger.MUTATION, "https://s.test/ch1")
        assertEquals(3, controller.state.value.progressTotal)
        assertEquals(1, controller.state.value.progressChunk)

        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-progress-summary", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("page-translator-progress-summary", useUnmergedTree = true)
            .assertTextContains("1/3", substring = true)
    }

    @Test fun retryFailedAppearsWhenFailedChunksAndHidesAfterRetry() {
        val controller = newController()
        controller.onTextBlocks(listOf("Halo"))
        gateway.pageError = AiException("HTTP 500: error")
        controller.translateText()
        compose.waitForIdle()
        assertEquals(1, controller.state.value.failedChunks)

        showPanel(controller)
        compose.waitForIdle()
        compose.onNodeWithTag("page-translator-retry-failed").performScrollTo().assertExists()

        gateway.pageError = null
        gateway.pageResult = listOf("Hello")
        compose.onNodeWithTag("page-translator-retry-failed").performClick()
        compose.waitForIdle()

        assertEquals(0, controller.state.value.failedChunks)
        compose.onNodeWithTag("page-translator-retry-failed").assertDoesNotExist()
    }

    private companion object {
        fun pngBytes(): ByteArray {
            val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.WHITE)
            val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
            for (x in 0 until 40 step 10) {
                for (y in 0 until 40 step 20) {
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + 5).toFloat(), (y + 5).toFloat(), paint)
                    canvas.drawRect((x + 5).toFloat(), (y + 10).toFloat(), (x + 10).toFloat(), (y + 15).toFloat(), paint)
                }
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        }
    }
}
