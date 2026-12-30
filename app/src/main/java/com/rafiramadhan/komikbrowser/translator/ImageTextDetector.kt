package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AiSettings

fun interface ImageTextDetector {
    suspend fun detect(
        settings: AiSettings,
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
    ): ImageTextResult
}

class VisionImageTextDetector(private val gateway: AiGateway) : ImageTextDetector {
    override suspend fun detect(
        settings: AiSettings,
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
    ): ImageTextResult = gateway.detectImageText(settings, bytes, mimeType, width, height)
}
