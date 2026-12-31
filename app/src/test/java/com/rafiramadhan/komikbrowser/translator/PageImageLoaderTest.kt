package com.rafiramadhan.komikbrowser.translator

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PageImageLoaderTest {
    private lateinit var server: MockWebServer
    private lateinit var loader: PageImageLoader

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        loader = PageImageLoader(OkHttpClient())
    }

    @After fun tearDown() {
        runCatching { server.shutdown() }
    }

    @Test fun loadSendsRefererUserAgentCookieAndReadsMime() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "image/webp; charset=binary")
                .setBody(Buffer().write(byteArrayOf(1, 2, 3))),
        )

        val result = runBlocking {
            loader.load(
                url = server.url("/img/page.webp").toString(),
                referer = "https://komik.test/chapter/1",
                userAgent = "KomikBrowser/1.0",
                cookie = "session=abc",
            )
        }

        assertArrayEquals(byteArrayOf(1, 2, 3), result.bytes)
        assertEquals("image/webp", result.mimeType)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("https://komik.test/chapter/1", request.getHeader("Referer"))
        assertEquals("KomikBrowser/1.0", request.getHeader("User-Agent"))
        assertEquals("session=abc", request.getHeader("Cookie"))
    }

    @Test fun loadFallsBackToExtensionMimeWhenHeaderMissing() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(byteArrayOf(9))),
        )

        val result = runBlocking {
            loader.load(server.url("/img/page.png").toString(), null, null, null)
        }

        assertEquals("image/png", result.mimeType)
    }

    @Test fun loadRejectsNonHttpUrl() {
        val error = runCatching {
            runBlocking { loader.load("file:///sdcard/a.png", null, null, null) }
        }.exceptionOrNull()

        assertTrue(error is AiException)
        assertEquals("Gagal mengunduh gambar halaman.", error!!.message)
    }

    @Test fun loadMapsHttpErrorToIndonesianMessage() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("forbidden"))

        val error = runCatching {
            runBlocking { loader.load(server.url("/img/a.jpg").toString(), null, null, null) }
        }.exceptionOrNull()

        assertTrue(error is AiException)
        assertEquals("Gagal mengunduh gambar halaman.", error!!.message)
    }

    @Test fun loadRejectsBodyLargerThanLimit() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(ByteArray(PageImageLoader.MAX_BYTES + 1))),
        )

        val error = runCatching {
            runBlocking { loader.load(server.url("/img/big.jpg").toString(), null, null, null) }
        }.exceptionOrNull()

        assertTrue(error is AiException)
        assertEquals("Gagal mengunduh gambar halaman.", error!!.message)
    }

    @Test fun loadRejectsChunkedBodyLargerThanLimit() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setChunkedBody(Buffer().write(ByteArray(PageImageLoader.MAX_BYTES + 1)), 64 * 1024),
        )

        val error = runCatching {
            runBlocking { loader.load(server.url("/img/big-stream.jpg").toString(), null, null, null) }
        }.exceptionOrNull()

        assertTrue(error is AiException)
        assertEquals("Gagal mengunduh gambar halaman.", error!!.message)
    }

    @Test fun loaderRejectsImageHostBlockedByAdblock() {
        val blocked = PageImageLoader(OkHttpClient()) { host -> host == "iklan.test" }
        val error = runCatching {
            runBlocking { blocked.load("https://iklan.test/banner.png", null, null, null) }
        }.exceptionOrNull()
        assertEquals("Gambar diblokir oleh pengaturan adblock.", error?.message)
        assertEquals(PageImageLoader.BLOCKED_ADBLOCK_CODE, (error as AiException).code)
        assertEquals(0, server.requestCount)

        val urlBlocked = PageImageLoader(OkHttpClient(), urlBlocker = { url -> url.contains("banner") })
        val urlError = runCatching {
            runBlocking { urlBlocked.load("https://cdn.test/banner.png", null, null, null) }
        }.exceptionOrNull()
        assertEquals(PageImageLoader.BLOCKED_ADBLOCK_CODE, (urlError as AiException).code)
    }

    @Test fun loadsDataImageUriWithoutNetwork() {
        val png = byteArrayOf(1, 2, 3, 4)
        val encoded = android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP)
        val result = runBlocking {
            loader.load("data:image/png;base64,$encoded", null, null, null)
        }
        assertArrayEquals(png, result.bytes)
        assertEquals("image/png", result.mimeType)
        assertEquals(0, server.requestCount)
    }

    @Test fun rejectsInvalidOversizedSvgAndAnimatedGifDataUris() {
        val bad = listOf(
            "data:image/png;base64,!!!",
            "data:text/html;base64,AAAA",
            "data:image/png;base64," + android.util.Base64.encodeToString(
                ByteArray(PageImageLoader.MAX_BYTES + 1),
                android.util.Base64.NO_WRAP,
            ),
            "data:image/svg+xml;base64," + android.util.Base64.encodeToString("<svg/>".toByteArray(), android.util.Base64.NO_WRAP),
            "data:image/gif;base64," + android.util.Base64.encodeToString(
                byteArrayOf('G'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), '8'.code.toByte(), '9'.code.toByte(), 'a'.code.toByte(),
                    1, 0, 1, 0, 0, 0, 0, 0x21, 0xF9.toByte(), 4, 0, 0, 0, 0, 0, 0, 0x21, 0xF9.toByte(), 4, 0, 0, 0, 0, 0, 0, 0x3B),
                android.util.Base64.NO_WRAP,
            ),
        )
        bad.forEach { url ->
            val error = runCatching { runBlocking { loader.load(url, null, null, null) } }.exceptionOrNull()
            assertTrue("url=$url", error is AiException)
        }
        assertEquals(0, server.requestCount)
        assertTrue(PageImageLoader.isAnimatedGif(byteArrayOf('G'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0, 0, 0, 0, 0, 0x21, 0xF9.toByte(), 0, 0x21, 0xF9.toByte())))
    }

    @Test fun retriesWithoutRefererOn403AndReturnsImage() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("forbidden"))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "image/jpeg")
                .setBody(Buffer().write(byteArrayOf(7, 8, 9))),
        )

        val result = runBlocking {
            loader.load(server.url("/img/a.jpg").toString(), "https://komik.test/ch", "UA", "s=1")
        }

        assertArrayEquals(byteArrayOf(7, 8, 9), result.bytes)
        val first = server.takeRequest()
        assertEquals("https://komik.test/ch", first.getHeader("Referer"))
        assertEquals("UA", first.getHeader("User-Agent"))
        val second = server.takeRequest()
        assertEquals(null, second.getHeader("Referer"))
        assertEquals("UA", second.getHeader("User-Agent"))
        assertEquals("s=1", second.getHeader("Cookie"))
    }

    @Test fun retriesWithoutRefererOn401And404() {
        listOf(401, 404).forEach { code ->
            server.enqueue(MockResponse().setResponseCode(code))
            server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(byteArrayOf(1))))
            val result = runBlocking {
                loader.load(server.url("/img/b.jpg").toString(), "https://komik.test/ref", null, null)
            }
            assertArrayEquals(byteArrayOf(1), result.bytes)
            server.takeRequest()
            assertEquals(null, server.takeRequest().getHeader("Referer"))
        }
    }

    @Test fun retryFailureStillMapsToErrorMessage() {
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setResponseCode(403))
        val error = runCatching {
            runBlocking { loader.load(server.url("/img/c.jpg").toString(), "https://komik.test", null, null) }
        }.exceptionOrNull()
        assertEquals("Gagal mengunduh gambar halaman.", error?.message)
        assertEquals(2, server.requestCount)
    }
}
