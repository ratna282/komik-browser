package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AiSettings

enum class TranslationMode { TEXT, IMAGE }

data class BlockRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class TranslationBlock(
    val rect: BlockRect,
    val original: String,
    val translated: String,
    /** Balon berada di area gelap: overlay memakai latar gelap + teks terang. */
    val darkBubble: Boolean = false,
)

data class PickedImage(val bytes: ByteArray, val mimeType: String, val width: Int, val height: Int)

class AiException(
    message: String,
    val code: String? = null,
    val retryAfterMs: Long? = null,
) : Exception(message)

/** Gateway opsional yang mendukung konteks kesinambungan antar chunk teks. */
interface ContextAwareTextGateway {
    suspend fun translatePageTextWithContext(
        settings: AiSettings,
        blocks: List<String>,
        context: List<String>,
    ): List<String?>
}

interface AiGateway {
    suspend fun listModels(baseUrl: String, apiKey: String): List<String>
    suspend fun translateText(settings: AiSettings, text: String): String
    suspend fun translateImage(
        settings: AiSettings,
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
    ): List<TranslationBlock>
    suspend fun testConnection(settings: AiSettings)
    suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?>

    suspend fun detectImageText(
        settings: AiSettings,
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
    ): ImageTextResult {
        val blocks = translateImage(settings, bytes, mimeType, width, height)
        return ImageTextResult(hasText = blocks.isNotEmpty(), blocks = blocks)
    }
}

data class ImageTextResult(val hasText: Boolean, val blocks: List<TranslationBlock>)

data class PageImageOverlay(
    val src: String,
    val blocks: List<TranslationBlock>,
    val index: Int = -1,
    val key: String = "",
)

data class PageImage(
    val src: String,
    val width: Int,
    val height: Int,
    val visible: Boolean = true,
    val key: String = "",
    val likelyNonComic: Boolean = false,
    val mimeType: String? = null,
)

class PageImageBytes(val bytes: ByteArray, val mimeType: String)

data class PageTextTranslation(val index: Int, val original: String, val translated: String)

enum class PageTranslationMode { TEXT, IMAGE, ALL }

enum class ScanTrigger {
    PAGE_FINISHED, SPA_ROUTE, DOM_SETTLE, MUTATION, SCROLL, MANUAL, RELOAD, TOGGLE_ON, BACK_FORWARD, NEXT_CHAPTER
}

enum class ScanStopReason { DONE, CANCELLED, STALE_GENERATION, ERROR, EMPTY_PASS }

data class ScanDiagnostics(
    val url: String = "",
    val loadGeneration: Int = 0,
    val lastTrigger: ScanTrigger? = null,
    val scannedNodes: Int = 0,
    val skipped: Map<String, Int> = emptyMap(),
    val initialChunks: Int = 0,
    val totalChunks: Int = 0,
    val completedChunks: Int = 0,
    val failedChunks: Int = 0,
    val stopReason: ScanStopReason? = null,
)

data class PageTranslationState(
    val mode: PageTranslationMode = PageTranslationMode.TEXT,
    val isLoading: Boolean = false,
    val error: String? = null,
    val textBlocks: List<String> = emptyList(),
    val translations: List<PageTextTranslation>? = null,
    val images: List<PageImage> = emptyList(),
    val selectedImage: PageImage? = null,
    val selectedImageBytes: PageImageBytes? = null,
    val imageResult: List<TranslationBlock>? = null,
    val applied: Boolean = false,
    val isPlainText: Boolean = false,
    val readerTheme: String = "default",
    val readerZoom: Int = 100,
    val progressChunk: Int = 0,
    val progressTotal: Int = 0,
    val imageItems: List<PageImageItem> = emptyList(),
    val imageBatchRunning: Boolean = false,
    val imageProgressTotal: Int = 0,
    val imageProgressDone: Int = 0,
    val imageProgressFailed: Int = 0,
    val visibleOnly: Boolean = true,
    val autoTranslate: Boolean = false,
    val restoredForCurrentLoad: Boolean = false,
    val imageConcurrency: Int = 2,
    val includeUiAttributes: Boolean = false,
    val translateTitle: Boolean = true,
    val isThrottledToSingle: Boolean = false,
    val skipLikelyNonComic: Boolean = true,
    val sessionRequests: Int = 0,
    val sessionCacheHits: Int = 0,
    val textWarnings: Int = 0,
    val peekOriginal: Boolean = false,
    val tabPaused: Boolean = false,
    val cacheEntryCount: Int = 0,
    val aiConfigured: Boolean = true,
    val nonVisionModel: Boolean = false,
    val failedChunks: Int = 0,
    val isScanningText: Boolean = false,
    val scanDiagnostics: ScanDiagnostics? = null,
    val loadGeneration: Int = 0,
)

data class TranslatorUiState(
    val ai: AiSettings = AiSettings(),
    val mode: TranslationMode = TranslationMode.TEXT,
    val isLoading: Boolean = false,
    val error: String? = null,
    val textResult: String? = null,
    val availableModels: List<String> = emptyList(),
    val modelsBaseUrl: String? = null,
    val selectedImage: PickedImage? = null,
    val blocks: List<TranslationBlock>? = null,
    val isTestingConnection: Boolean = false,
    val connectionMessage: String? = null,
    val connectionOk: Boolean = false,
    val connectionLatencyMs: Long? = null,
)

enum class ImageItemStatus { PENDING, TRANSLATING, DONE, NO_TEXT, ERROR }

data class PageImageItem(
    val index: Int,
    val image: PageImage,
    val status: ImageItemStatus = ImageItemStatus.PENDING,
    val blocks: List<TranslationBlock> = emptyList(),
    val error: String? = null,
    val errorCode: String? = null,
)