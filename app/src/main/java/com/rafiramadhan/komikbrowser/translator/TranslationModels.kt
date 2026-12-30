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
}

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
)
