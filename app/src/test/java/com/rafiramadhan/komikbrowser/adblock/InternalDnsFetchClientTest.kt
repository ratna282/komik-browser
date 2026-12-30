package com.rafiramadhan.komikbrowser.adblock

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InternalDnsFetchClientTest {
    private lateinit var dohServer: MockWebServer
    private lateinit var webServer: MockWebServer
    private lateinit var client: InternalDnsFetchClient

    @Before fun setUp() {
        dohServer = MockWebServer().apply { start() }
        webServer = MockWebServer().apply { start() }
        client = InternalDnsFetchClient(DohDnsResolver(OkHttpClient()), OkHttpClient())
    }

    @After fun tearDown() {
        runCatching { dohServer.shutdown() }
        runCatching { webServer.shutdown() }
    }

    private fun dohUrl() = dohServer.url("/dns-query").toString()

    private fun wireAnswer(host: String, ip: ByteArray?, rcode: Int = 0): ByteArray {
        val out = ByteArrayOutputStream()
        fun u16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
        fun u32(v: Long) { out.write(((v shr 24) and 0xFF).toInt()); out.write(((v shr 16) and 0xFF).toInt()); out.write(((v shr 8) and 0xFF).toInt()); out.write((v and 0xFF).toInt()) }
        u16(0x1234); u16(0x8180 or rcode); u16(1); u16(if (ip == null) 0 else 1); u16(0); u16(0)
        for (label in host.split('.')) { out.write(label.length); out.write(label.toByteArray(Charsets.UTF_8)) }
        out.write(0); u16(1); u16(1)
        if (ip != null) {
            u16(0xC00C); u16(1); u16(1); u32(60L); u16(ip.size); out.write(ip)
        }
        return out.toByteArray()
    }

    private fun enqueueDohAnswer(host: String, ip: ByteArray?, rcode: Int = 0) {
        dohServer.enqueue(
            MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "application/dns-message")
                .setBody(Buffer().write(wireAnswer(host, ip, rcode))),
        )
    }

    private fun targetUrl(path: String = "/hello"): String =
        "http://example.test:${webServer.port}$path"

    @Test fun getIsResolvedViaDohAndFetchedWithPinnedIp() = runBlocking {
        enqueueDohAnswer("example.test", byteArrayOf(127, 0, 0, 1))
        webServer.enqueue(
            MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "text/plain")
                .setBody("halo"),
        )

        val outcome = client.fetch(
            InterceptedRequest(
                url = targetUrl(),
                method = "GET",
                headers = mapOf("User-Agent" to "TesUA/1.0", "Referer" to "https://contoh.test/"),
            ),
            dohUrl(),
        )

        val response = outcome as FetchOutcome.Response
        assertEquals(200, response.statusCode)
        assertArrayEquals("halo".toByteArray(), response.body)
        val sent = webServer.takeRequest()
        assertEquals("/hello", sent.path)
        assertEquals("TesUA/1.0", sent.getHeader("User-Agent"))
        assertEquals("https://contoh.test/", sent.getHeader("Referer"))
    }

    @Test fun dnsBlockedHostReturnsBlockedWithoutFetching() = runBlocking {
        enqueueDohAnswer("example.test", null, rcode = 3)

        val outcome = client.fetch(InterceptedRequest(targetUrl(), "GET"), dohUrl())

        assertEquals(FetchOutcome.Blocked, outcome)
        assertEquals(0, webServer.requestCount)
    }

    @Test fun dohFailureFallsBackToNull() = runBlocking {
        dohServer.enqueue(MockResponse().setResponseCode(500))
        dohServer.enqueue(MockResponse().setResponseCode(500))

        val outcome = client.fetch(InterceptedRequest(targetUrl(), "GET"), dohUrl())

        assertNull(outcome)
        assertEquals(0, webServer.requestCount)
    }

    @Test fun nonGetAndRangeRequestsFallBackWithoutResolving() = runBlocking {
        assertNull(client.fetch(InterceptedRequest(targetUrl(), "POST"), dohUrl()))
        assertNull(
            client.fetch(
                InterceptedRequest(targetUrl(), "GET", mapOf("Range" to "bytes=0-10")),
                dohUrl(),
            ),
        )
        assertEquals(0, dohServer.requestCount)
        assertEquals(0, webServer.requestCount)
    }

    @Test fun oversizedBodyFallsBackToNull() = runBlocking {
        enqueueDohAnswer("example.test", byteArrayOf(127, 0, 0, 1))
        webServer.enqueue(MockResponse().setResponseCode(200).setBody("123456789"))
        val small = InternalDnsFetchClient(
            DohDnsResolver(OkHttpClient()),
            OkHttpClient(),
            maxBodyBytes = 4,
        )

        val outcome = small.fetch(InterceptedRequest(targetUrl(), "GET"), dohUrl())

        assertNull(outcome)
    }

    @Test fun ipLiteralHostFallsBackWithoutResolving() = runBlocking {
        val url = "http://127.0.0.1:${webServer.port}/hello"
        assertNull(client.fetch(InterceptedRequest(url, "GET"), dohUrl()))
        assertEquals(0, dohServer.requestCount)
        assertTrue(true)
    }
}
