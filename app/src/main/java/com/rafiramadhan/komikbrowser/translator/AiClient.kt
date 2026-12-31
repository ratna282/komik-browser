package com.rafiramadhan.komikbrowser.translator

import android.util.Base64
import com.rafiramadhan.komikbrowser.settings.AiSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

class AiClient(httpClient: OkHttpClient) : AiGateway, ContextAwareTextGateway {
    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(90, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val request = requestBuilder(AiUrl.modelsUrl(baseUrl), apiKey).get().build()
        val body = execute(request)
        try {
            val data = JSONObject(body).optJSONArray("data")
                ?: throw AiException(INVALID_RESPONSE)
            val models = mutableListOf<String>()
            for (i in 0 until data.length()) {
                val id = data.optJSONObject(i)?.optString("id").orEmpty()
                if (id.isNotBlank()) models += id
            }
            models
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException(INVALID_RESPONSE)
        }
    }

    override suspend fun translateText(settings: AiSettings, text: String): String = withContext(Dispatchers.IO) {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", PromptBuilder.systemPrompt(settings.targetLanguage, settings.styleInstruction)))
            .put(JSONObject().put("role", "user").put("content", PromptBuilder.textUserPrompt(text)))
        val payload = JSONObject().put("model", settings.model).put("messages", messages)
        val body = execute(jsonRequest(AiUrl.chatCompletionsUrl(settings.baseUrl), settings.apiKey, payload))
        ResponseParser.parseText(extractContent(body))
    }

    override suspend fun translateImage(
        settings: AiSettings,
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
    ): List<TranslationBlock> = withContext(Dispatchers.IO) {
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val userContent = JSONArray()
            .put(JSONObject().put("type", "text").put("text", PromptBuilder.imageUserPrompt(width, height)))
            .put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", "data:$mimeType;base64,$base64")),
            )
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", PromptBuilder.systemPrompt(settings.targetLanguage, settings.styleInstruction)))
            .put(JSONObject().put("role", "user").put("content", userContent))
        val payload = JSONObject().put("model", settings.model).put("messages", messages)
        val body = execute(jsonRequest(AiUrl.chatCompletionsUrl(settings.baseUrl), settings.apiKey, payload))
        ResponseParser.parseImage(extractContent(body), width, height)
    }

    override suspend fun testConnection(settings: AiSettings): Unit = withContext(Dispatchers.IO) {
        val messages = JSONArray()
            .put(JSONObject().put("role", "user").put("content", "Balas satu kata: OK"))
        val payload = JSONObject().put("model", settings.model).put("messages", messages)
        val body = execute(jsonRequest(AiUrl.chatCompletionsUrl(settings.baseUrl), settings.apiKey, payload))
        extractContent(body)
    }

    override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> =
        translatePageTextWithContext(settings, blocks, emptyList())

    override suspend fun translatePageTextWithContext(
        settings: AiSettings,
        blocks: List<String>,
        context: List<String>,
    ): List<String?> = withContext(Dispatchers.IO) {
        val messages = JSONArray()
            .put(
                JSONObject()
                    .put("role", "system")
                    .put("content", PromptBuilder.pageTextSystemPrompt(settings.targetLanguage, settings.styleInstruction)),
            )
            .put(
                JSONObject()
                    .put("role", "user")
                    .put("content", PromptBuilder.pageTextUserPrompt(blocks, context)),
            )
        val payload = JSONObject().put("model", settings.model).put("messages", messages)
        val body = execute(jsonRequest(AiUrl.chatCompletionsUrl(settings.baseUrl), settings.apiKey, payload))
        ResponseParser.parsePageTranslations(extractContent(body), blocks.size)
    }

    override suspend fun detectImageText(
        settings: AiSettings,
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
    ): ImageTextResult = withContext(Dispatchers.IO) {
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val userContent = JSONArray()
            .put(JSONObject().put("type", "text").put("text", PromptBuilder.imageTextPrompt(width, height)))
            .put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", "data:$mimeType;base64,$base64")),
            )
        val messages = JSONArray()
            .put(
                JSONObject()
                    .put("role", "system")
                    .put("content", PromptBuilder.imageTextSystemPrompt(settings.targetLanguage, settings.styleInstruction)),
            )
            .put(JSONObject().put("role", "user").put("content", userContent))
        val payload = JSONObject().put("model", settings.model).put("messages", messages)
        val body = execute(jsonRequest(AiUrl.chatCompletionsUrl(settings.baseUrl), settings.apiKey, payload))
        ResponseParser.parseImageText(extractContent(body), width, height)
    }

    private fun requestBuilder(url: String, apiKey: String): Request.Builder {
        val builder = Request.Builder().url(url)
        if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer ${apiKey.trim()}")
        return builder
    }

    private fun jsonRequest(url: String, apiKey: String, payload: JSONObject): Request =
        requestBuilder(url, apiKey).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()

    /** Satu kali retry dengan exponential backoff untuk 429/5xx/jaringan; menghormati Retry-After. */
    private suspend fun execute(request: Request): String {
        var attempt = 0
        while (true) {
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = runCatching {
                            JSONObject(body).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                        }.getOrNull() ?: body.take(200).ifBlank { response.message }
                        val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
                            ?.takeIf { it > 0 }
                            ?.let { (it * 1000L).coerceAtMost(MAX_RETRY_AFTER_MS) }
                        throw AiException("HTTP ${response.code}: $message", "HTTP_${response.code}", retryAfter)
                    }
                    return body
                }
            } catch (e: AiException) {
                if (attempt == 0 && isRetryable(e)) {
                    val wait = e.retryAfterMs ?: (RETRY_BASE_MS shl attempt)
                    if (wait > 0) delay(wait)
                    attempt++
                    continue
                }
                throw e
            } catch (e: InterruptedIOException) {
                if (attempt == 0) {
                    delay(RETRY_BASE_MS shl attempt)
                    attempt++
                    continue
                }
                throw AiException("Permintaan ke model timeout. Coba lagi.", "TIMEOUT")
            } catch (e: IOException) {
                if (attempt == 0) {
                    delay(RETRY_BASE_MS shl attempt)
                    attempt++
                    continue
                }
                throw AiException("Gagal terhubung ke model. Periksa koneksi jaringan. Detail: ${e.message}", "NETWORK")
            }
        }
    }

    private fun isRetryable(e: AiException): Boolean {
        val code = e.code ?: return false
        if (code == "HTTP_429") return true
        val http = code.removePrefix("HTTP_").toIntOrNull()
        return http != null && http in 500..599
    }

    private fun extractContent(body: String): String {
        return try {
            val choices = JSONObject(body).optJSONArray("choices")
                ?: throw AiException(INVALID_RESPONSE)
            val message = choices.optJSONObject(0)?.optJSONObject("message")
            val content = if (message != null && message.has("content") && !message.isNull("content")) {
                message.optString("content")
            } else {
                null
            }
            if (content.isNullOrBlank()) throw AiException(INVALID_RESPONSE)
            content
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException(INVALID_RESPONSE)
        }
    }

    private companion object {
        const val INVALID_RESPONSE = "Respons model bukan JSON yang valid."
        const val RETRY_BASE_MS = 250L
        const val MAX_RETRY_AFTER_MS = 10_000L
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
