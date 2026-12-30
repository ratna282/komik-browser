package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.proxy.BrowserProxyController
import com.rafiramadhan.komikbrowser.proxy.ProxyOverrideSink
import com.rafiramadhan.komikbrowser.proxy.ProxySettings
import com.rafiramadhan.komikbrowser.proxy.ProxyType
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FilterListUpdaterTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private val store = InMemoryKeyValueStore()

    @Before fun setUp() {
        val certificate = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .build()
        val serverCertificates = HandshakeCertificates.Builder()
            .heldCertificate(certificate)
            .build()
        server = MockWebServer()
        server.useHttps(serverCertificates.sslSocketFactory(), false)
        server.start()
        val clientCertificates = HandshakeCertificates.Builder()
            .addTrustedCertificate(certificate.certificate)
            .build()
        client = OkHttpClient.Builder()
            .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
            .build()
    }

    @After fun tearDown() {
        server.shutdown()
    }

    private fun url() = "https://localhost:${server.port}/filters.txt"

    @Test fun cachePersistsEtagAndSendsConditionalHeaders() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("||iklan.test^\n")
                .setHeader("ETag", "\"v1\"")
                .setHeader("Last-Modified", "Wed, 21 Oct 2015 07:28:00 GMT"),
        )
        val updater = FilterListUpdater(client, store)
        val first = updater.update(listOf(url()))
        assertTrue("report=$first", first.allOk)
        val firstRequest = server.takeRequest()
        assertNull(firstRequest.getHeader("If-None-Match"))
        assertEquals("||iklan.test^\n", FilterListUpdater(client, store).cache.get(url())?.text)

        server.enqueue(MockResponse().setResponseCode(304))
        val second = updater.update(listOf(url()))
        assertTrue(second.allOk)
        assertTrue(second.results.single().notModified)
        val secondRequest = server.takeRequest()
        assertEquals("\"v1\"", secondRequest.getHeader("If-None-Match"))
        assertEquals("Wed, 21 Oct 2015 07:28:00 GMT", secondRequest.getHeader("If-Modified-Since"))
        assertEquals("||iklan.test^\n", updater.cache.get(url())?.text)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("||iklan.test^\n||banner.test^\n")
                .setHeader("ETag", "\"v2\""),
        )
        val third = updater.update(listOf(url()))
        assertTrue(third.allOk)
        assertFalse(third.results.single().notModified)
        assertEquals("||iklan.test^\n||banner.test^\n", updater.cache.get(url())?.text)
    }

    @Test fun rejectsNonHttpsUrlsWithoutHittingNetwork() = runBlocking {
        val report = FilterListUpdater(client, store).update(
            listOf("http://localhost/list.txt", "file:///tmp/list.txt", "ftp://example.test/x"),
        )
        assertEquals(3, report.results.size)
        assertTrue(report.results.all { !it.ok })
        assertTrue(report.results.all { it.message.orEmpty().contains("HTTPS") })
        assertEquals(0, server.requestCount)
        assertEquals(10L * 1024 * 1024, FilterListUpdater.MAX_BYTES)
    }

    @Test fun oversizedChunkedAndPlainResponsesAreCutOffAndKeepOldCache() = runBlocking<Unit> {
        server.enqueue(MockResponse().setResponseCode(200).setBody("||lama.test^\n"))
        val updater = FilterListUpdater(client, store, maxBytes = 1024L)
        assertTrue(updater.update(listOf(url())).allOk)
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(200).setChunkedBody("x".repeat(4096), 256))
        val chunked = updater.update(listOf(url()))
        assertFalse(chunked.results.single().ok)
        assertEquals("||lama.test^\n", updater.cache.get(url())?.text)
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(200).setBody("y".repeat(4096)))
        val plain = updater.update(listOf(url()))
        assertFalse(plain.results.single().ok)
        assertEquals("||lama.test^\n", updater.cache.get(url())?.text)
        server.takeRequest()
    }

    @Test fun failedDownloadKeepsOldCache() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("||lama.test^\n"))
        val updater = FilterListUpdater(client, store)
        assertTrue(updater.update(listOf(url())).allOk)
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(500).setBody("rusak"))
        val failed = updater.update(listOf(url()))
        assertFalse(failed.results.single().ok)
        assertEquals("||lama.test^\n", updater.cache.get(url())?.text)
    }

    @Test fun cancellationIsRethrownAndDoesNotWriteCache() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("||telat.test^\n")
                .setBodyDelay(10, TimeUnit.SECONDS),
        )
        val target = url()
        val updater = FilterListUpdater(client, store)
        val deferred = async { updater.update(listOf(target)) }
        server.takeRequest(5, TimeUnit.SECONDS)
        deferred.cancel()
        try {
            deferred.await()
            fail("expected CancellationException")
        } catch (expected: CancellationException) {
            // expected
        }
        assertNull(updater.cache.get(target))
    }

    @Test fun usesProxyFromBrowserProxyController() = runBlocking {
        val proxyServer = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val seenLine = CompletableFuture<String>()
        thread(isDaemon = true) {
            runCatching {
                proxyServer.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
                    seenLine.complete(reader.readLine().orEmpty())
                    socket.getOutputStream().write(
                        "HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".toByteArray(),
                    )
                    socket.getOutputStream().flush()
                }
            }
        }
        val controller = BrowserProxyController(
            sink = object : ProxyOverrideSink {
                override fun apply(host: String, port: Int, bypass: List<String>) = Unit
                override fun clear() = Unit
            },
            supportsWebViewOverride = { true },
        )
        try {
            controller.apply(
                ProxySettings(
                    enabled = true,
                    type = ProxyType.HTTP,
                    host = "127.0.0.1",
                    port = proxyServer.localPort,
                ),
            )
            val proxiedClient = client.newBuilder()
                .proxySelector(controller.proxySelector())
                .build()
            val report = FilterListUpdater(proxiedClient, store).update(listOf("https://filter.example/list.txt"))
            assertFalse(report.results.single().ok)
            assertEquals("CONNECT filter.example:443 HTTP/1.1", seenLine.get(5, TimeUnit.SECONDS))
        } finally {
            controller.close()
            runCatching { proxyServer.close() }
        }
    }
}
