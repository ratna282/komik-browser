package com.rafiramadhan.komikbrowser.update

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: UpdateRepository

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        repository = UpdateRepository(
            httpClient = OkHttpClient(),
            apiBaseUrl = server.url("/").toString().trimEnd('/'),
            repo = "o/r",
        )
    }

    @After fun tearDown() {
        server.shutdown()
    }

    private fun releaseBody(tag: String = "v0.2.0", assets: JSONArray): String =
        JSONObject()
            .put("tag_name", tag)
            .put("body", "  Fitur baru\nPerbaikan bug  ")
            .put("html_url", "https://github.com/o/r/releases/tag/$tag")
            .put("assets", assets)
            .toString()

    private fun asset(name: String, path: String, size: Long = 1234L): JSONObject =
        JSONObject()
            .put("name", name)
            .put("browser_download_url", server.url("/$path").toString())
            .put("size", size)

    @Test fun fetchLatestParsesReleaseAndAssets() {
        val assets = JSONArray()
            .put(asset("catatan.txt", "notes.txt", 10))
            .put(asset("komik-browser-0.2.0.apk", "dl/komik.apk", 4321))
            .put(asset("komik-browser-0.2.0.apk.sha256", "dl/komik.apk.sha256", 80))
        server.enqueue(MockResponse().setBody(releaseBody(assets = assets)))

        val release = repository.fetchLatest()

        assertEquals("0.2.0", release.versionName)
        assertEquals("v0.2.0", release.tagName)
        assertEquals("Fitur baru\nPerbaikan bug", release.notes)
        assertEquals("komik-browser-0.2.0.apk", release.apkName)
        assertEquals(server.url("/dl/komik.apk").toString(), release.apkUrl)
        assertEquals(4321L, release.apkSizeBytes)
        assertEquals(server.url("/dl/komik.apk.sha256").toString(), release.sha256Url)
        val request = server.takeRequest()
        assertEquals("/repos/o/r/releases/latest", request.path)
        assertEquals("application/vnd.github+json", request.getHeader("Accept"))
        assertEquals(UpdateRepository.USER_AGENT, request.getHeader("User-Agent"))
    }

    @Test fun releaseWithoutChecksumStillParses() {
        val assets = JSONArray().put(asset("komik-browser-0.2.0.apk", "dl/komik.apk", 100))
        server.enqueue(MockResponse().setBody(releaseBody(assets = assets)))

        val release = repository.fetchLatest()

        assertNull(release.sha256Url)
        assertEquals("komik-browser-0.2.0.apk", release.apkName)
    }

    @Test fun http404GivesFriendlyMessage() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("{}"))
        assertFetchFails("Rilis pembaruan belum tersedia.")
    }

    @Test fun rateLimitGivesFriendlyMessage() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("{}"))
        assertFetchFails("Batas pemeriksaan pembaruan tercapai. Coba lagi nanti.")
    }

    @Test fun serverErrorIncludesStatusCode() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))
        assertFetchFails("Gagal memeriksa pembaruan (HTTP 500).")
    }

    @Test fun releaseWithoutApkGivesFriendlyMessage() {
        val assets = JSONArray().put(asset("catatan.txt", "notes.txt", 10))
        server.enqueue(MockResponse().setBody(releaseBody(assets = assets)))
        assertFetchFails("Rilis terbaru tidak menyertakan APK.")
    }

    @Test fun malformedJsonGivesFriendlyMessage() {
        server.enqueue(MockResponse().setBody("bukan json"))
        assertFetchFails("Format rilis tidak dikenali.")
    }

    @Test fun releaseWithoutTagGivesFriendlyMessage() {
        server.enqueue(MockResponse().setBody(JSONObject().put("assets", JSONArray()).toString()))
        assertFetchFails("Format rilis tidak dikenali.")
    }

    @Test fun networkFailureGivesFriendlyMessage() {
        server.shutdown()
        assertFetchFails("Tidak dapat memeriksa pembaruan. Periksa koneksi internet.")
    }

    @Test fun fetchTextReturnsBodyAndRejectsHttpError() {
        server.enqueue(MockResponse().setBody("abc123  komik-browser-0.2.0.apk\n"))
        assertEquals("abc123  komik-browser-0.2.0.apk\n", repository.fetchText(server.url("/dl/checksum").toString()))
        server.enqueue(MockResponse().setResponseCode(500))
        try {
            repository.fetchText(server.url("/dl/checksum").toString())
            fail("Seharusnya melempar UpdateException")
        } catch (e: UpdateException) {
            assertTrue(e.message!!.contains("HTTP 500"))
        }
    }

    private fun assertFetchFails(expectedMessage: String) {
        try {
            repository.fetchLatest()
            fail("Seharusnya melempar UpdateException")
        } catch (e: UpdateException) {
            assertEquals(expectedMessage, e.message)
        }
    }
}
