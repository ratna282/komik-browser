package com.rafiramadhan.komikbrowser.translator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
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
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class PageImageBatchTest {
    private class FakeGateway : AiGateway {
        var pageResult: List<String?> = emptyList()
        var imageResult: List<TranslationBlock> = emptyList()
        var imageError: Exception? = null
        var imageCalls = 0
        var pageCalls = 0

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()
        override suspend fun translateText(settings: AiSettings, text: String): String = text
        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> {
            imageCalls++
            imageError?.let { throw it }
            return imageResult
        }

        override suspend fun testConnection(settings: AiSettings) = Unit
        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
            pageCalls++
            return pageResult
        }
    }

    private class FakeLoader(private val bytes: ByteArray, private val mime: String = "image/png") :
        PageImageLoader(OkHttpClient()) {
        val calls = mutableListOf<String>()
        override suspend fun load(
            url: String,
            referer: String?,
            userAgent: String?,
            cookie: String?,
        ): PageImageBytes {
            calls += url
            return PageImageBytes(bytes, mime)
        }
    }

    private val store = InMemoryKeyValueStore()
    private val settingsStore = AppSettingsStore(store)
    private val gateway = FakeGateway()

    private fun imageBytes(width: Int = 200, height: Int = 200, color: Int = Color.RED): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(color)
        val paint = Paint()
        val cell = 32
        var y = 0
        var row = 0
        while (y < height) {
            var x = 0
            var col = 0
            while (x < width) {
                paint.color = if ((row + col) % 2 == 0) Color.BLACK else Color.WHITE
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat(), paint)
                x += cell
                col++
            }
            y += cell
            row++
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    private fun blankBytes(width: Int = 200, height: Int = 200): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    private fun image(index: Int, visible: Boolean = true) =
        PageImage("https://img.test/$index.png", 200, 200, visible)

    private fun TestScope.newController(
        bytes: ByteArray,
        cache: TranslationCache? = null,
        detector: ImageTextDetector,
        imageTimeoutMs: Long = PageTranslationController.IMAGE_TIMEOUT_MS,
    ): PageTranslationController = PageTranslationController(
        scope = this,
        settingsStore = settingsStore,
        gateway = gateway,
        imageLoader = FakeLoader(bytes),
        cache = cache,
        detector = detector,
        imageTimeoutMs = imageTimeoutMs,
    )

    private fun blocksFor(url: String): List<TranslationBlock> =
        listOf(TranslationBlock(BlockRect(20f, 40f, 120f, 100f), "Asli $url", "Terjemahan $url"))

    @Test fun allImagesBatchProcessesMoreThanFortySequentiallyWithProgress() = runTest {
        val bytes = imageBytes()
        val seen = mutableListOf<String>()
        val detector = ImageTextDetector { _, _, _, _, _ ->
            seen += "detect"
            ImageTextResult(true, blocksFor("x"))
        }
        val controller = newController(bytes, detector = detector)
        val images = (0 until 45).map { image(it) }
        controller.onImages(images)

        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(45, state.imageItems.size)
        assertTrue(state.imageItems.all { it.status == ImageItemStatus.DONE })
        assertTrue(state.imageItems.all { it.blocks.size == 1 })
        assertFalse(state.imageBatchRunning)
        assertEquals(45, state.imageProgressTotal)
        assertEquals(45, state.imageProgressDone)
        assertEquals(0, state.imageProgressFailed)
        assertNull(state.error)
        assertEquals(45, seen.size)
    }

    @Test fun visibleOnlyBatchSkipsHiddenImages() = runTest {
        val bytes = imageBytes()
        var calls = 0
        val detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            ImageTextResult(true, blocksFor("v"))
        }
        val controller = newController(bytes, detector = detector)
        controller.onImages(listOf(image(0, true), image(1, false), image(2, true)))

        controller.translateVisibleImages()
        advanceUntilIdle()

        val items = controller.state.value.imageItems
        assertEquals(ImageItemStatus.DONE, items[0].status)
        assertEquals(ImageItemStatus.PENDING, items[1].status)
        assertEquals(ImageItemStatus.DONE, items[2].status)
        assertEquals(2, calls)
        assertEquals(2, controller.state.value.imageProgressTotal)

        controller.translateAllImages()
        advanceUntilIdle()
        assertEquals(ImageItemStatus.DONE, controller.state.value.imageItems[1].status)
        assertTrue(controller.state.value.imageItems.all { it.status == ImageItemStatus.DONE })
        assertEquals(5, calls)
    }

    @Test fun visibleOnlyWhenNoVisibleImagesShowsError() = runTest {
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            ImageTextResult(true, blocksFor("none"))
        })
        controller.onImages(listOf(image(0, false)))
        controller.translateVisibleImages()
        advanceUntilIdle()
        assertEquals("Tidak ada gambar untuk diterjemahkan.", controller.state.value.error)
        assertFalse(controller.state.value.imageBatchRunning)
    }

    @Test fun noTextResultBecomesNoTextStatusNotError() = runTest {
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            ImageTextResult(false, emptyList())
        })
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        advanceUntilIdle()

        val item = controller.state.value.imageItems.single()
        assertEquals(ImageItemStatus.NO_TEXT, item.status)
        assertTrue(item.blocks.isEmpty())
        assertNull(item.error)
        assertEquals(1, controller.state.value.imageProgressDone)
        assertEquals(0, controller.state.value.imageProgressFailed)
        assertNull(controller.state.value.error)
    }

    @Test fun failingImageIsMarkedErrorAndBatchContinues() = runTest {
        val bytes = imageBytes()
        val loader = object : PageImageLoader(OkHttpClient()) {
            var count = 0
            override suspend fun load(
                url: String,
                referer: String?,
                userAgent: String?,
                cookie: String?,
            ): PageImageBytes {
                count++
                if (count == 1) throw AiException("Gagal mengunduh gambar halaman.")
                return PageImageBytes(bytes, "image/png")
            }
        }
        val controller = PageTranslationController(
            scope = this,
            settingsStore = settingsStore,
            gateway = gateway,
            imageLoader = loader,
            detector = { _, _, _, _, _ -> ImageTextResult(true, blocksFor("ok")) },
        )
        controller.onImages(listOf(image(0), image(1)))
        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(ImageItemStatus.ERROR, state.imageItems[0].status)
        assertEquals("Gagal mengunduh gambar halaman.", state.imageItems[0].error)
        assertEquals(ImageItemStatus.DONE, state.imageItems[1].status)
        assertEquals(2, state.imageProgressDone)
        assertEquals(1, state.imageProgressFailed)
        assertFalse(state.imageBatchRunning)
    }

    @Test fun cancelImageBatchStopsProcessingAndResetsTranslatingItem() = runTest {
        val gate = CompletableDeferred<Unit>()
        var started = false
        val detector = ImageTextDetector { _, _, _, _, _ ->
            started = true
            gate.await()
            ImageTextResult(true, blocksFor("x"))
        }
        val controller = newController(imageBytes(), detector = detector)
        controller.onImages(listOf(image(0), image(1)))
        controller.translateAllImages()
        runCurrent()
        assertTrue(started)
        assertEquals(ImageItemStatus.TRANSLATING, controller.state.value.imageItems[0].status)

        controller.cancelImageBatch()
        gate.complete(Unit)
        advanceUntilIdle()

        val state = controller.state.value
        assertFalse(state.imageBatchRunning)
        assertEquals(ImageItemStatus.PENDING, state.imageItems[0].status)
        assertEquals(ImageItemStatus.PENDING, state.imageItems[1].status)
        assertTrue(state.imageItems.all { it.blocks.isEmpty() })
    }

    @Test fun modeChangeAndRestoreCancelRunningBatch() = runTest {
        val gate = CompletableDeferred<Unit>()
        val detector = ImageTextDetector { _, _, _, _, _ ->
            gate.await()
            ImageTextResult(true, blocksFor("x"))
        }
        val controller = newController(imageBytes(), detector = detector)
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        runCurrent()

        controller.setMode(PageTranslationMode.TEXT)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(PageTranslationMode.TEXT, controller.state.value.mode)
        assertFalse(controller.state.value.imageBatchRunning)
        assertEquals(ImageItemStatus.PENDING, controller.state.value.imageItems.single().status)
    }

    @Test fun restoreClearsImageBlocksAndStatuses() = runTest {
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            ImageTextResult(true, blocksFor("x"))
        })
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        advanceUntilIdle()
        assertEquals(ImageItemStatus.DONE, controller.state.value.imageItems.single().status)

        controller.restore()
        val item = controller.state.value.imageItems.single()
        assertEquals(ImageItemStatus.PENDING, item.status)
        assertTrue(item.blocks.isEmpty())
        assertEquals(0, controller.state.value.imageProgressDone)
    }

    @Test fun cacheAvoidsDetectorOnSecondRun() = runTest {
        val bytes = imageBytes()
        val cache = TranslationCache()
        var calls = 0
        val detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            ImageTextResult(true, blocksFor("cached"))
        }
        val first = newController(bytes, cache = cache, detector = detector)
        first.onImages(listOf(image(0)))
        first.translateAllImages()
        advanceUntilIdle()
        assertEquals(1, calls)
        val firstBlocks = first.state.value.imageItems.single().blocks

        val second = newController(bytes, cache = cache, detector = detector)
        second.onImages(listOf(image(0)))
        second.translateAllImages()
        advanceUntilIdle()

        assertEquals(1, calls)
        assertEquals(ImageItemStatus.DONE, second.state.value.imageItems.single().status)
        assertEquals(firstBlocks, second.state.value.imageItems.single().blocks)
    }

    @Test fun cachedNoTextResultBecomesNoTextOnSecondRun() = runTest {
        val bytes = imageBytes()
        val cache = TranslationCache()
        var calls = 0
        val detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            ImageTextResult(false, emptyList())
        }
        val first = newController(bytes, cache = cache, detector = detector)
        first.onImages(listOf(image(0)))
        first.translateAllImages()
        advanceUntilIdle()
        assertEquals(ImageItemStatus.NO_TEXT, first.state.value.imageItems.single().status)

        val second = newController(bytes, cache = cache, detector = detector)
        second.onImages(listOf(image(0)))
        second.translateAllImages()
        advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(ImageItemStatus.NO_TEXT, second.state.value.imageItems.single().status)
    }

    @Test fun slowImageIsAutoSkippedAfterTimeout() = runTest {
        val detector = ImageTextDetector { _, _, _, _, _ ->
            delay(60_000)
            ImageTextResult(true, blocksFor("late"))
        }
        val controller = newController(imageBytes(), detector = detector, imageTimeoutMs = 50)
        controller.onImages(listOf(image(0), image(1)))
        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(2, state.imageProgressDone)
        assertEquals(2, state.imageProgressFailed)
        assertTrue(state.imageItems.all { it.status == ImageItemStatus.ERROR })
        assertEquals(PageTranslationController.IMAGE_TIMEOUT_MESSAGE, state.imageItems[0].error)
        assertFalse(state.imageBatchRunning)
    }

    @Test fun tallImageIsSlicedAndBlocksMergedToFullImageCoordinates() = runTest {
        val tall = imageBytes(400, 2500)
        val detectorCalls = mutableListOf<Pair<Int, Int>>()
        val detector = ImageTextDetector { _, _, _, width, height ->
            detectorCalls += width to height
            ImageTextResult(
                true,
                listOf(TranslationBlock(BlockRect(50f, 50f, 200f, 150f), "Asli", "Terjemahan")),
            )
        }
        val controller = newController(tall, detector = detector)
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        advanceUntilIdle()

        val slices = ImageSlicer.plan(400, 2500)
        assertEquals(slices.size, detectorCalls.size)
        assertTrue(slices.size >= 2)
        assertTrue(detectorCalls.all { it.first == 400 })
        val item = controller.state.value.imageItems.single()
        assertEquals(ImageItemStatus.DONE, item.status)
        assertEquals(slices.size, item.blocks.size)
        // Last slice's block maps near the full image bottom.
        val last = item.blocks.last()
        val expectedTop = (slices.last().top + 50) / 2500f * 1000f
        assertEquals(expectedTop, last.rect.top, 0.5f)
        assertTrue(item.blocks.all { it.rect.top in 0f..1000f && it.rect.bottom in 0f..1000f })
    }

    @Test fun allModeSupportsTextThenImageBatchSequentially() = runTest {
        gateway.pageResult = listOf("Hello")
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            ImageTextResult(true, blocksFor("all"))
        })
        controller.setMode(PageTranslationMode.ALL)
        assertEquals(PageTranslationMode.ALL, controller.state.value.mode)
        controller.onTextBlocks(listOf("Halo"))
        controller.onImages(listOf(image(0), image(1)))

        controller.translateText()
        advanceUntilIdle()
        assertEquals("Hello", controller.state.value.translations!!.single().translated)
        assertTrue(controller.state.value.imageItems.all { it.status == ImageItemStatus.PENDING })

        controller.translateAllImages()
        advanceUntilIdle()
        val state = controller.state.value
        assertEquals("Hello", state.translations!!.single().translated)
        assertTrue(state.imageItems.all { it.status == ImageItemStatus.DONE })
        assertEquals(2, state.imageProgressDone)
        assertEquals(1, gateway.pageCalls)
        assertEquals(2, state.imageItems.sumOf { it.blocks.size })
        assertNull(state.error)
    }

    @Test fun textAndImageBatchRunConcurrentlyInAllMode() = runTest {
        gateway.pageResult = listOf("Hello")
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            ImageTextResult(true, blocksFor("all"))
        })
        controller.setMode(PageTranslationMode.ALL)
        controller.onTextBlocks(listOf("Halo"))
        controller.onImages(listOf(image(0)))

        controller.translateText()
        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals("Hello", state.translations!!.single().translated)
        assertEquals(ImageItemStatus.DONE, state.imageItems.single().status)
        assertEquals(1, state.imageProgressDone)
        assertFalse(state.isLoading)
        assertFalse(state.imageBatchRunning)
    }

    @Test fun blankSliceIsSkippedLocallyWithoutCallingDetector() = runTest {
        var calls = 0
        val controller = newController(blankBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            ImageTextResult(true, blocksFor("blank"))
        })
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        advanceUntilIdle()

        assertEquals(0, calls)
        val state = controller.state.value
        assertEquals(ImageItemStatus.NO_TEXT, state.imageItems.single().status)
        assertEquals(1, state.imageProgressDone)
        assertEquals(0, state.imageProgressFailed)
    }

    @Test fun duplicateImageUrlsCoalesceIntoSingleDetectorCall() = runTest {
        var calls = 0
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            delay(30)
            ImageTextResult(true, blocksFor("dup"))
        })
        val same = image(7)
        controller.onImages(listOf(same, same.copy(visible = true)))
        controller.translateAllImages()
        advanceUntilIdle()

        assertEquals(1, calls)
        val state = controller.state.value
        assertTrue(state.imageItems.all { it.status == ImageItemStatus.DONE })
        assertEquals(2, state.imageProgressDone)
    }

    @Test fun likelyNonComicImagesAreSkippedByDefault() = runTest {
        var calls = 0
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            ImageTextResult(true, blocksFor("icon"))
        })
        val icon = PageImage("https://img.test/icon.png", 100, 100, visible = true, key = "k-icon", likelyNonComic = true)
        val real = image(0)
        controller.onImages(listOf(icon, real))
        controller.translateAllImages()
        advanceUntilIdle()

        assertEquals(1, calls)
        val state = controller.state.value
        assertEquals(ImageItemStatus.PENDING, state.imageItems[0].status)
        assertEquals(ImageItemStatus.DONE, state.imageItems[1].status)
        assertEquals(1, state.imageProgressTotal)
    }

    @Test fun rateLimitThrottlesRemainingBatchToSingleAndContinues() = runTest {
        val seen = mutableListOf<String>()
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, width, _ ->
            seen += "call"
            if (seen.size == 1) throw AiException("HTTP 429: too many requests")
            ImageTextResult(true, blocksFor("ok$width"))
        })
        controller.onImages((0 until 4).map { image(it) })
        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertTrue(state.isThrottledToSingle)
        assertEquals(ImageItemStatus.ERROR, state.imageItems[0].status)
        assertEquals("HTTP_429", state.imageItems[0].errorCode)
        assertTrue(state.imageItems.drop(1).all { it.status == ImageItemStatus.DONE })
        assertEquals(4, state.imageProgressDone)
        assertEquals(1, state.imageProgressFailed)
    }

    @Test fun mergeImagesAppendsNewLazyImagesWithoutResettingDoneItems() = runTest {
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            ImageTextResult(true, blocksFor("m"))
        })
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        advanceUntilIdle()
        assertEquals(ImageItemStatus.DONE, controller.state.value.imageItems[0].status)

        val added = controller.mergeImages(listOf(image(0), image(1)))
        assertEquals(1, added)
        assertEquals(2, controller.state.value.images.size)
        assertEquals(ImageItemStatus.DONE, controller.state.value.imageItems[0].status)
        assertEquals(ImageItemStatus.PENDING, controller.state.value.imageItems[1].status)
    }

    @Test fun openPanelCancelsRunningBatch() = runTest {
        val gate = CompletableDeferred<Unit>()
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            gate.await()
            ImageTextResult(true, blocksFor("x"))
        })
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        advanceUntilIdle()

        controller.openPanel()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(controller.state.value.images.isEmpty())
        assertTrue(controller.state.value.imageItems.isEmpty())
        assertFalse(controller.state.value.imageBatchRunning)
    }

    @Test fun nonVisionErrorStopsBothImageWorkersWithSingleClearMessage() = runTest {
        var calls = 0
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            throw AiException("HTTP 400: model does not support image input", "HTTP_400")
        })
        controller.onImages((0 until 6).map { image(it) })
        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(PageTranslationController.NON_VISION_MESSAGE, state.error)
        assertTrue(state.imageItems.all { it.status == ImageItemStatus.ERROR })
        assertTrue(state.imageItems.all { it.error == PageTranslationController.NON_VISION_MESSAGE })
        assertTrue("two workers may each fail once before stopping, got $calls", calls <= 2)
        assertEquals(6, state.imageProgressDone)
        assertEquals(6, state.imageProgressFailed)
        assertFalse(state.imageBatchRunning)
    }

    @Test fun allModeStillCompletesTextWhenImageModelIsNonVision() = runTest {
        gateway.pageResult = listOf("Terjemahan")
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            throw AiException("HTTP 422: vision unsupported", "HTTP_422")
        })
        controller.setMode(PageTranslationMode.ALL)
        controller.onTextBlocks(listOf("Asli"))
        controller.onImages(listOf(image(0)))
        controller.translateText()
        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertEquals(listOf("Terjemahan"), state.translations!!.map { it.translated })
        assertEquals(PageTranslationController.NON_VISION_MESSAGE, state.error)
        assertEquals(ImageItemStatus.ERROR, state.imageItems.single().status)
        assertFalse(state.isLoading)
        assertFalse(state.imageBatchRunning)
    }

    @Test fun slowSliceTimesOutPerSliceAndDoesNotBlockOtherImage() = runTest {
        val controller = newController(
            imageBytes(height = 200),
            detector = ImageTextDetector { _, _, _, _, _ ->
                throw AiException("timeout", "TIMEOUT")
            },
        )
        controller.onImages(listOf(image(0), image(1)))
        controller.translateAllImages()
        advanceUntilIdle()

        val state = controller.state.value
        assertTrue(state.imageItems.all { it.status == ImageItemStatus.ERROR })
        assertEquals(2, state.imageProgressFailed)
        assertEquals(ImageItemStatus.ERROR, state.imageItems[0].status)
        assertEquals(2, state.imageProgressDone)
    }

    @Test fun imageTimeoutConstantIsPerSliceRange() {
        assertTrue(PageTranslationController.IMAGE_TIMEOUT_MS in 15_000L..20_000L)
    }

    @Test fun retryFailedImagesProcessesOnlyPreviouslyFailedItems() = runTest {
        var failFirst = true
        var calls = 0
        val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
            calls++
            if (failFirst && calls == 1) throw AiException("HTTP 500: sementara")
            ImageTextResult(true, blocksFor("retry"))
        })
        controller.onImages(listOf(image(0), image(1)))
        controller.translateAllImages()
        advanceUntilIdle()
        assertEquals(1, controller.state.value.imageProgressFailed)
        assertEquals(1, controller.state.value.imageProgressDone - 1)

        failFirst = false
        calls = 0
        controller.retryFailedImages()
        advanceUntilIdle()
        val state = controller.state.value
        assertEquals(1, calls)
        assertTrue(state.imageItems.all { it.status == ImageItemStatus.DONE })
        assertEquals(0, state.imageProgressFailed)
        assertEquals(1, state.imageProgressDone)
    }

    @Test fun darkSlicesProduceDarkBubbleBlocksForAdaptiveContrast() = runTest {
        val dark = imageBytes().let { bytes ->
            val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            val out = ByteArrayOutputStream()
            android.graphics.Bitmap.createBitmap(200, 200, android.graphics.Bitmap.Config.ARGB_8888).also { target ->
                val canvas = android.graphics.Canvas(target)
                canvas.drawColor(Color.BLACK)
                val paint = Paint().apply { color = Color.DKGRAY }
                for (x in 0 until 200 step 20) canvas.drawRect(x.toFloat(), 0f, (x + 10).toFloat(), 200f, paint)
                target.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            out.toByteArray()
        }
        val controller = newController(dark, detector = ImageTextDetector { _, _, _, _, _ ->
            ImageTextResult(true, blocksFor("dark").map { it.copy(darkBubble = false) })
        })
        controller.onImages(listOf(image(0)))
        controller.translateAllImages()
        advanceUntilIdle()
        val item = controller.state.value.imageItems.single()
        assertEquals(ImageItemStatus.DONE, item.status)
        assertTrue(item.blocks.isNotEmpty())
        assertTrue(item.blocks.all { it.darkBubble })
    }
}
