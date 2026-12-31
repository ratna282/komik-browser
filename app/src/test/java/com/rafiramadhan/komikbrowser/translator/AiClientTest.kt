package com.rafiramadhan.komikbrowser.translator

import android.util.Base64
import com.rafiramadhan.komikbrowser.settings.AiSettings
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: AiClient
    private lateinit var settings: AiSettings

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        client = AiClient(OkHttpClient())
        settings = AiSettings(
            baseUrl = server.url("/v1").toString(),
            apiKey = "test-key",
            model = "plan",
            targetLanguage = "Indonesia",
            styleInstruction = "bahasa gaul",
        )
    }

    @After fun tearDown() {
        runCatching { server.shutdown() }
    }

    @Test fun translateTextSendsSystemAndUserMessages() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"content\":\" Halo \"}}]}"),
        )

        val result = runBlocking { client.translateText(settings, "Halo") }

        assertEquals("Halo", result)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/chat/completions", request.path)
        assertEquals("Bearer test-key", request.getHeader("Authorization"))
        val body = JSONObject(request.body.readUtf8())
        assertEquals("plan", body.getString("model"))
        val messages = body.getJSONArray("messages")
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertTrue(messages.getJSONObject(0).getString("content").contains("bahasa gaul"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertTrue(messages.getJSONObject(1).getString("content").contains("Halo"))
    }

    @Test fun translateTextOmitsAuthorizationWhenApiKeyBlank() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"content\":\"Halo\"}}]}"),
        )

        runBlocking { client.translateText(settings.copy(apiKey = ""), "Halo") }

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test fun translateImageSendsDataUrlAndParsesBlocks() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val content = JSONObject()
            .put(
                "blocks",
                JSONArray().put(
                    JSONObject()
                        .put("x1", 0)
                        .put("y1", 0)
                        .put("x2", 500)
                        .put("y2", 500)
                        .put("original", "Halo")
                        .put("translated", "Hello"),
                ),
            )
            .toString()
        val response = JSONObject()
            .put(
                "choices",
                JSONArray().put(
                    JSONObject().put("message", JSONObject().put("content", content)),
                ),
            )
            .toString()
        server.enqueue(MockResponse().setResponseCode(200).setBody(response))

        val blocks = runBlocking { client.translateImage(settings, bytes, "image/png", 1000, 2000) }

        assertEquals(1, blocks.size)
        assertEquals(BlockRect(0f, 0f, 500f, 1000f), blocks.single().rect)
        assertEquals("Halo", blocks.single().original)
        assertEquals("Hello", blocks.single().translated)

        val request = server.takeRequest()
        assertEquals("/v1/chat/completions", request.path)
        val body = JSONObject(request.body.readUtf8())
        val userContent = body.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals("text", userContent.getJSONObject(0).getString("type"))
        val text = userContent.getJSONObject(0).getString("text")
        assertTrue(text.contains("lebar=1000"))
        assertTrue(text.contains("tinggi=2000"))
        assertEquals("image_url", userContent.getJSONObject(1).getString("type"))
        val expectedUrl = "data:image/png;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        assertEquals(
            expectedUrl,
            userContent.getJSONObject(1).getJSONObject("image_url").getString("url"),
        )
    }

    @Test fun detectImageTextSendsPromptAndParsesHasTextResult() {
        val bytes = byteArrayOf(5, 6, 7)
        val content = JSONObject()
            .put("hasText", true)
            .put(
                "blocks",
                JSONArray().put(
                    JSONObject()
                        .put("x1", 100)
                        .put("y1", 200)
                        .put("x2", 300)
                        .put("y2", 400)
                        .put("original", "Halo")
                        .put("translated", "Hello"),
                ),
            )
            .toString()
        val response = JSONObject()
            .put(
                "choices",
                JSONArray().put(
                    JSONObject().put("message", JSONObject().put("content", content)),
                ),
            )
            .toString()
        server.enqueue(MockResponse().setResponseCode(200).setBody(response))

        val result = runBlocking { client.detectImageText(settings, bytes, "image/jpeg", 500, 1000) }

        assertTrue(result.hasText)
        assertEquals(1, result.blocks.size)
        assertEquals(BlockRect(50f, 200f, 150f, 400f), result.blocks.single().rect)
        assertEquals("Hello", result.blocks.single().translated)

        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertTrue(body.getJSONArray("messages").getJSONObject(0).getString("content").contains("komik"))
        val userContent = body.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertTrue(userContent.getJSONObject(0).getString("text").contains("lebar=500"))
        val expectedUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        assertEquals(
            expectedUrl,
            userContent.getJSONObject(1).getJSONObject("image_url").getString("url"),
        )
    }

    @Test fun detectImageTextNoTextIsNotAnError() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"content\":\"{\\\"hasText\\\":false,\\\"blocks\\\":[]}\"}}]}"),
        )

        val result = runBlocking { client.detectImageText(settings, byteArrayOf(1), "image/png", 100, 100) }

        assertTrue(result.hasText.not())
        assertTrue(result.blocks.isEmpty())
    }

    @Test fun testConnectionPostsMinimalChatRequest() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}"),
        )

        runBlocking { client.testConnection(settings) }

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/chat/completions", request.path)
        assertEquals("Bearer test-key", request.getHeader("Authorization"))
        val body = JSONObject(request.body.readUtf8())
        assertEquals("plan", body.getString("model"))
        val messages = body.getJSONArray("messages")
        assertTrue(messages.length() >= 1)
        assertEquals("user", messages.getJSONObject(0).getString("role"))
    }

    @Test fun testConnectionHttpErrorBecomesAiException() {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("{\"error\":{\"message\":\"invalid api key\"}}"),
        )

        val error = runCatching { runBlocking { client.testConnection(settings) } }.exceptionOrNull()

        assertTrue(error is AiException)
        assertTrue(error!!.message!!.contains("HTTP 401"))
        assertTrue(error.message!!.contains("invalid api key"))
    }

    @Test fun testConnectionInvalidBodyBecomesAiException() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("bukan json"))

        val error = runCatching { runBlocking { client.testConnection(settings) } }.exceptionOrNull()

        assertTrue(error is AiException)
    }

    @Test fun testConnectionRejectsMissingOrBlankContent() {
        listOf(
            "{\"choices\":[{\"message\":{}}]}",
            "{\"choices\":[{\"message\":{\"content\":\"   \"}}]}",
            "{\"choices\":[]}",
        ).forEach { body ->
            server.enqueue(MockResponse().setResponseCode(200).setBody(body))

            val error = runCatching { runBlocking { client.testConnection(settings) } }.exceptionOrNull()

            assertTrue("body=$body error=$error", error is AiException)
            assertEquals("Respons model bukan JSON yang valid.", error!!.message)
        }
    }

    @Test fun translatePageTextSendsNumberedBlocksAndParsesTranslations() {
        val content = "{\"translations\":[{\"id\":0,\"text\":\"Hello\"},{\"id\":1,\"text\":\"World\"}]}"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"content\":${JSONObject.quote(content)}}}]}"),
        )

        val result = runBlocking {
            client.translatePageText(settings, listOf("Halo", "Dunia"))
        }

        assertEquals(listOf("Hello", "World"), result)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/chat/completions", request.path)
        val body = JSONObject(request.body.readUtf8())
        assertEquals("plan", body.getString("model"))
        val messages = body.getJSONArray("messages")
        assertTrue(messages.getJSONObject(0).getString("content").contains("bahasa gaul"))
        val userPrompt = messages.getJSONObject(1).getString("content")
        assertTrue(userPrompt.contains("[0] Halo"))
        assertTrue(userPrompt.contains("[1] Dunia"))
    }

    @Test fun listModelsReadsDataIds() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"data\":[{\"id\":\"plan\"},{\"id\":\"mimo-v2.5\"}]}"),
        )

        val models = runBlocking { client.listModels(settings.baseUrl, "test-key") }

        assertEquals(listOf("plan", "mimo-v2.5"), models)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/v1/models", request.path)
        assertEquals("Bearer test-key", request.getHeader("Authorization"))
    }

    @Test fun httpErrorUsesApiErrorMessage() {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("{\"error\":{\"message\":\"invalid api key\"}}"),
        )

        val error = runCatching { runBlocking { client.translateText(settings, "Halo") } }.exceptionOrNull()

        assertTrue(error is AiException)
        assertTrue(error!!.message!!.contains("invalid api key"))
        assertTrue(error.message!!.contains("401"))
    }

    @Test fun nonJsonSuccessBodyThrowsAiException() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("bukan json"))

        val error = runCatching { runBlocking { client.translateText(settings, "Halo") } }.exceptionOrNull()

        assertTrue(error is AiException)
    }

    @Test fun retriesOnceOn429HonoringRetryAfterHeader() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "1").setBody("{\"error\":{\"message\":\"slow down\"}}"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"choices\":[{\"message\":{\"content\":\"Halo\"}}]}"))

        val started = System.currentTimeMillis()
        val result = runBlocking { client.translateText(settings, "Halo") }
        val elapsed = System.currentTimeMillis() - started

        assertEquals("Halo", result)
        assertEquals(2, server.requestCount)
        assertTrue("should wait for Retry-After: $elapsed ms", elapsed >= 900)
    }

    @Test fun retriesOnceOn5xxThenSucceeds() {
        server.enqueue(MockResponse().setResponseCode(503).setBody("down"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"choices\":[{\"message\":{\"content\":\"Ok\"}}]}"))

        val result = runBlocking { client.translateText(settings, "Halo") }

        assertEquals("Ok", result)
        assertEquals(2, server.requestCount)
    }

    @Test fun structuredErrorCodeIsExposedAnd4xxIsNotRetried() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("{\"error\":{\"message\":\"bad model\"}}"))

        val error = runCatching { runBlocking { client.translateText(settings, "Halo") } }.exceptionOrNull()

        assertTrue(error is AiException)
        assertEquals("HTTP_400", (error as AiException).code)
        assertEquals(1, server.requestCount)
    }

    @Test fun pageTextWithContextSendsContextForContinuation() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"content\":\"{\\\"translations\\\":[{\\\"id\\\":0,\\\"text\\\":\\\"Hello\\\"}]}\"}}]}"),
        )

        val result = runBlocking {
            client.translatePageTextWithContext(settings, listOf("Lanjutan"), listOf("Baris sebelumnya"))
        }

        assertEquals(listOf("Hello"), result)
        val body = JSONObject(server.takeRequest().body.readUtf8())
        val user = body.getJSONArray("messages").getJSONObject(1).getString("content")
        assertTrue(user.contains("Baris sebelumnya"))
        assertTrue(user.contains("[0] Lanjutan"))
    }

    @Test fun ioFailureBecomesConnectionAiException() {

        val dead = MockWebServer()
        dead.start()
        val url = dead.url("/v1").toString()
        dead.shutdown()

        val error = runCatching {
            runBlocking { client.translateText(settings.copy(baseUrl = url), "Halo") }
        }.exceptionOrNull()

        assertTrue(error is AiException)
        assertTrue(error!!.message!!.contains("Gagal terhubung"))
    }
}
