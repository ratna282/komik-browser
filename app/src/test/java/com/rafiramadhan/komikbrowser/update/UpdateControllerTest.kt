package com.rafiramadhan.komikbrowser.update

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateControllerTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private lateinit var tempDir: File
    private lateinit var scope: CoroutineScope
    private val store = InMemoryKeyValueStore()
    private val installer = FakeInstaller()
    private var now = 1_800_000_000_000L

    private val apkBytes = ByteArray(96 * 1024) { index -> (index % 251).toByte() }
    private val apkSha = sha256Hex(apkBytes)

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient()
        tempDir = Files.createTempDirectory("update-test").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After fun tearDown() {
        scope.cancel()
        server.shutdown()
        tempDir.deleteRecursively()
    }

    private fun controller(
        autoCheckEnabled: Boolean = true,
        currentVersionName: String = "0.1.0",
        downloadDir: File? = tempDir,
    ): UpdateController = UpdateController(
        scope = scope,
        httpClient = client,
        store = store,
        installer = installer,
        downloadDir = downloadDir,
        currentVersionName = currentVersionName,
        clockMs = { now },
        apiBaseUrl = server.url("/").toString().trimEnd('/'),
        repo = "o/r",
        autoCheckEnabled = autoCheckEnabled,
    )

    private fun releaseJson(
        tag: String = "v0.2.0",
        notes: String = "Fitur baru",
        withApk: Boolean = true,
        withSha: Boolean = true,
    ): String {
        val assets = JSONArray()
        if (withApk) {
            assets.put(
                JSONObject()
                    .put("name", "komik-browser-${tag.removePrefix("v")}.apk")
                    .put("browser_download_url", server.url("/dl/komik.apk").toString())
                    .put("size", apkBytes.size),
            )
        }
        if (withSha) {
            assets.put(
                JSONObject()
                    .put("name", "komik-browser-${tag.removePrefix("v")}.apk.sha256")
                    .put("browser_download_url", server.url("/dl/komik.apk.sha256").toString())
                    .put("size", 90),
            )
        }
        return JSONObject()
            .put("tag_name", tag)
            .put("body", notes)
            .put("html_url", "https://github.com/o/r/releases/tag/$tag")
            .put("assets", assets)
            .toString()
    }

    private fun enqueueRelease(tag: String = "v0.2.0", notes: String = "Fitur baru", withApk: Boolean = true, withSha: Boolean = true) {
        server.enqueue(MockResponse().setBody(releaseJson(tag = tag, notes = notes, withApk = withApk, withSha = withSha)))
    }

    private fun usePathDispatcher(tag: String = "v0.2.0", notes: String = "Fitur baru", sha: String = apkSha, body: ByteArray = apkBytes) {
        val release = releaseJson(tag = tag, notes = notes)
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse = when (request.path) {
                "/repos/o/r/releases/latest" -> MockResponse().setBody(release)
                "/dl/komik.apk.sha256" -> MockResponse().setBody("$sha  komik-browser-0.2.0.apk\n")
                "/dl/komik.apk" -> MockResponse().setBody(Buffer().write(body))
                else -> MockResponse().setResponseCode(404)
            }
        }
    }

    private fun waitFor(timeoutMs: Long = 5000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Kondisi tidak tercapai dalam ${timeoutMs}ms")
    }

    @Test fun manualCheckFindsNewerVersionAndShowsDialog() {
        enqueueRelease(tag = "v0.2.0", notes = "Fitur baru\nPerbaikan bug")
        val controller = controller()

        controller.checkManually()

        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }
        val state = controller.state.value
        assertTrue(state.dialogVisible)
        assertEquals("0.2.0", state.release?.versionName)
        assertEquals("Fitur baru\nPerbaikan bug", state.release?.notes)
        assertNotNull(state.release?.sha256Url)
        assertEquals(now.toString(), store.getString(UpdateController.KEY_LAST_CHECK_MS))
    }

    @Test fun manualCheckUpToDateReportsMessageWithoutDialog() {
        enqueueRelease(tag = "v0.1.0")
        val controller = controller()

        controller.checkManually()

        waitFor { controller.state.value.phase == UpdatePhase.UP_TO_DATE }
        val state = controller.state.value
        assertFalse(state.dialogVisible)
        assertEquals("Kamu sudah memakai versi terbaru (0.1.0).", state.message)
        controller.consumeMessage()
        assertEquals(null, controller.state.value.message)
    }

    @Test fun automaticCheckIsThrottledForOneDayAndManualBypassesIt() {
        enqueueRelease(tag = "v0.1.0")
        enqueueRelease(tag = "v0.1.0")
        enqueueRelease(tag = "v0.1.0")
        val controller = controller()

        controller.checkAutomatically()
        waitFor { controller.state.value.phase == UpdatePhase.UP_TO_DATE }
        waitFor { server.requestCount == 1 }

        now += UpdateController.CHECK_INTERVAL_MS - 1
        controller.checkAutomatically()
        Thread.sleep(150)
        assertEquals(1, server.requestCount)

        controller.checkManually()
        waitFor { server.requestCount == 2 }
        waitFor { controller.state.value.phase == UpdatePhase.UP_TO_DATE }

        controller.dismissDialog()
        now += UpdateController.CHECK_INTERVAL_MS
        controller.checkAutomatically()
        waitFor { server.requestCount == 3 }
        waitFor { controller.state.value.phase == UpdatePhase.UP_TO_DATE }
    }

    @Test fun automaticCheckSkippedWhenDisabled() {
        enqueueRelease()
        val controller = controller(autoCheckEnabled = false)

        controller.checkAutomatically()
        Thread.sleep(150)

        assertEquals(0, server.requestCount)
        assertEquals(UpdatePhase.IDLE, controller.state.value.phase)
    }

    @Test fun automaticCheckIsSilentOnFailureWhileManualShowsDialog() {
        server.enqueue(MockResponse().setResponseCode(500))
        val controller = controller()

        controller.checkAutomatically()
        waitFor { controller.state.value.phase == UpdatePhase.FAILED }
        assertFalse(controller.state.value.dialogVisible)
        assertEquals(null, controller.state.value.message)

        server.enqueue(MockResponse().setResponseCode(500))
        store.remove(UpdateController.KEY_LAST_CHECK_MS)
        controller.checkManually()
        waitFor { controller.state.value.dialogVisible }
        assertEquals("Gagal memeriksa pembaruan (HTTP 500).", controller.state.value.message)

        enqueueRelease()
        controller.confirmAction()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }
        assertTrue(controller.state.value.dialogVisible)
    }

    @Test fun automaticCheckFailureDoesNotWriteLastCheckTimestamp() {
        server.enqueue(MockResponse().setResponseCode(500))
        val controller = controller()
        controller.checkAutomatically()
        waitFor { controller.state.value.phase == UpdatePhase.FAILED }
        assertEquals(null, store.getString(UpdateController.KEY_LAST_CHECK_MS))
    }

    @Test fun downloadVerifiesChecksumAndLaunchesInstaller() {
        usePathDispatcher()
        val controller = controller()
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.confirmAction()

        waitFor { installer.installed.isNotEmpty() }
        waitFor { controller.state.value.dialogVisible.not() }
        assertEquals(1, installer.installed.size)
        val apk = installer.installed.single()
        assertTrue(apk.isFile)
        assertEquals("komik-browser-0.2.0.apk", apk.name)
        assertTrue(apk.readBytes().contentEquals(apkBytes))
        assertEquals(UpdatePhase.READY_TO_INSTALL, controller.state.value.phase)
        assertEquals(apk.absolutePath, controller.state.value.apkPath)
        assertFalse(apk.parentFile!!.listFiles()!!.any { it.name.endsWith(".part") })
    }

    @Test fun downloadChecksumMismatchFailsAndDoesNotInstall() {
        usePathDispatcher(sha = "0".repeat(64))
        val controller = controller()
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.confirmAction()

        waitFor { controller.state.value.phase == UpdatePhase.FAILED }
        assertTrue(installer.installed.isEmpty())
        assertTrue(controller.state.value.dialogVisible)
        assertEquals("Berkas pembaruan rusak (checksum tidak cocok).", controller.state.value.message)
        assertTrue(tempDir.listFiles()!!.isEmpty())
    }

    @Test fun installWithoutPermissionOpensSettingsAndKeepsReadyState() {
        installer.allowed = false
        usePathDispatcher()
        val controller = controller()
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.confirmAction()

        waitFor { controller.state.value.phase == UpdatePhase.READY_TO_INSTALL }
        waitFor { installer.permissionOpened == 1 }
        assertTrue(installer.installed.isEmpty())
        assertTrue(controller.state.value.dialogVisible)
        assertTrue(controller.state.value.message!!.contains("Izinkan pemasangan"))

        installer.allowed = true
        controller.confirmAction()
        waitFor { installer.installed.size == 1 }
    }

    @Test fun dismissKeepsAvailableReleaseAndManualCheckReopensWithoutNetwork() {
        enqueueRelease()
        val controller = controller()
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.dismissDialog()
        assertFalse(controller.state.value.dialogVisible)
        assertEquals(UpdatePhase.AVAILABLE, controller.state.value.phase)

        controller.checkManually()
        assertTrue(controller.state.value.dialogVisible)
        Thread.sleep(150)
        assertEquals(1, server.requestCount)
    }

    @Test fun releaseWithoutChecksumFailsBeforeDownloadingApk() {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse = when (request.path) {
                "/repos/o/r/releases/latest" -> MockResponse().setBody(releaseJson(withSha = false))
                else -> MockResponse().setResponseCode(404)
            }
        }
        val controller = controller()
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.confirmAction()

        waitFor { controller.state.value.phase == UpdatePhase.FAILED }
        assertEquals("Rilis tidak menyertakan checksum SHA-256.", controller.state.value.message)
        assertTrue(installer.installed.isEmpty())
    }

    @Test fun downloadHttpErrorFailsWithStatusMessage() {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse = when (request.path) {
                "/repos/o/r/releases/latest" -> MockResponse().setBody(releaseJson())
                "/dl/komik.apk.sha256" -> MockResponse().setBody("$apkSha  komik-browser-0.2.0.apk\n")
                else -> MockResponse().setResponseCode(500)
            }
        }
        val controller = controller()
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.confirmAction()

        waitFor { controller.state.value.phase == UpdatePhase.FAILED }
        assertEquals("Gagal mengunduh pembaruan (HTTP 500).", controller.state.value.message)
        assertTrue(tempDir.listFiles()!!.isEmpty())
    }

    @Test fun downloadWithoutDirectoryFailsGracefully() {
        enqueueRelease()
        val controller = controller(downloadDir = null)
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.confirmAction()

        waitFor { controller.state.value.phase == UpdatePhase.FAILED }
        assertEquals("Tidak dapat menyimpan berkas pembaruan.", controller.state.value.message)
        assertTrue(controller.state.value.dialogVisible)
    }

    @Test fun cancelDownloadReturnsToAvailableAndRemovesPartialFile() {
        val largeBody = ByteArray(512 * 1024) { index -> (index % 253).toByte() }
        val largeSha = sha256Hex(largeBody)
        val release = releaseJson()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse = when (request.path) {
                "/repos/o/r/releases/latest" -> MockResponse().setBody(release)
                "/dl/komik.apk.sha256" -> MockResponse().setBody("$largeSha  komik-browser-0.2.0.apk\n")
                "/dl/komik.apk" -> MockResponse()
                    .setBody(Buffer().write(largeBody))
                    .throttleBody(1024, 30, TimeUnit.MILLISECONDS)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val controller = controller()
        controller.checkManually()
        waitFor { controller.state.value.phase == UpdatePhase.AVAILABLE }

        controller.confirmAction()
        waitFor { controller.state.value.phase == UpdatePhase.DOWNLOADING }
        waitFor(2000) { (tempDir.listFiles()?.sumOf { it.length() } ?: 0L) > 0L }

        controller.cancelDownload()

        assertEquals(UpdatePhase.AVAILABLE, controller.state.value.phase)
        assertTrue(controller.state.value.dialogVisible)
        waitFor(2000) { tempDir.listFiles()?.isEmpty() == true }
        assertTrue(installer.installed.isEmpty())

        // Unduhan ulang setelah batal harus tetap berhasil.
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse = when (request.path) {
                "/dl/komik.apk.sha256" -> MockResponse().setBody("$largeSha  komik-browser-0.2.0.apk\n")
                "/dl/komik.apk" -> MockResponse().setBody(Buffer().write(largeBody))
                else -> MockResponse().setResponseCode(404)
            }
        }
        controller.confirmAction()
        waitFor(10000) { installer.installed.size == 1 }
        assertTrue(installer.installed.single().readBytes().contentEquals(largeBody))
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private class FakeInstaller(var allowed: Boolean = true) : UpdateInstaller {
        var permissionOpened = 0
        val installed = mutableListOf<File>()

        override fun canInstallPackages(): Boolean = allowed

        override fun openInstallPermissionSettings() {
            permissionOpened++
        }

        override fun install(apkFile: File): Boolean {
            installed += apkFile
            return allowed
        }
    }
}
