package com.rafiramadhan.komikbrowser.translator

object AiUrl {
    private const val CHAT_SUFFIX = "/chat/completions"

    fun chatCompletionsUrl(baseUrl: String): String {
        val base = normalize(baseUrl)
        return if (base.endsWith(CHAT_SUFFIX)) base else "$base$CHAT_SUFFIX"
    }

    fun modelsUrl(baseUrl: String): String = "${normalize(baseUrl)}/models"

    private fun normalize(baseUrl: String): String = baseUrl.trim().trimEnd('/')
}
