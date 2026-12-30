package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AiSettings

enum class TranslationMode { TEXT, IMAGE }

data class BlockRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class TranslationBlock(val rect: BlockRect, val original: String, val translated: String)

data class PickedImage(val bytes: ByteArray, val mimeType: String, val width: Int, val height: Int)

class AiException(message: String) : Exception(message)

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
}

data class PageImage(val src: String, val width: Int, val height: Int)

class PageImageBytes(val bytes: ByteArray, val mimeType: String)

data class PageTextTranslation(val index: Int, val original: String, val translated: String)

enum class PageTranslationMode { TEXT, IMAGE }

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
)

data class TranslatorUiState(
    val ai: AiSettings = AiSettings(),
    val mode: TranslationMode = TranslationMode.TEXT,
    val isLoading: Boolean = false,
    val error: String? = null,
    val textResult: String? = null,
    val availableModels: List<String> = emptyList(),
    val selectedImage: PickedImage? = null,
    val blocks: List<TranslationBlock>? = null,
    val isTestingConnection: Boolean = false,
    val connectionMessage: String? = null,
    val connectionOk: Boolean = false,
    val connectionLatencyMs: Long? = null,
)
