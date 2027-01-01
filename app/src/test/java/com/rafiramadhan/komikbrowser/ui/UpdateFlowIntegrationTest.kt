package com.rafiramadhan.komikbrowser.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.rafiramadhan.komikbrowser.BuildConfig
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import com.rafiramadhan.komikbrowser.update.UpdateInstaller
import com.rafiramadhan.komikbrowser.update.UpdatePhase
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpdateFlowIntegrationTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: AppViewModel
    private val installer = RecordingInstaller()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val updateDir: File get() = File(context.cacheDir, "updates")
    private val apkBytes = ByteArray(64 * 1024) { index -> (index % 239).toByte() }
    private val apkSha = MessageDigest.getInstance("SHA-256").digest(apkBytes).joinToString("") { "%02x".format(it) }

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        val base = server.url("/").toString().trimEnd('/')
        val assets = JSONArray()
            .put(
                JSONObject()
                    .put("name", "komik-browser-0.3.0.apk")
                    .put("browser_download_url", "$base/dl/komik-browser-0.3.0.apk")
                    .put("size", apkBytes.size),
            )
            .put(
                JSONObject()
                    .put("name", "komik-browser-0.3.0.apk.sha256")
                    .put("browser_download_url", "$base/dl/komik-browser-0.3.0.apk.sha256")
                    .put("size", 90),
            )
        val release = JSONObject()
            .put("tag_name", "v0.3.0")
            .put("body", "Catatan rilis 0.3.0")
            .put("html_url", "https://github.com/ratna282/komik-browser/releases/tag/v0.3.0")
            .put("assets", assets)
            .toString()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/repos/ratna282/komik-browser/releases/latest" -> MockResponse().setBody(release)
                "/dl/komik-browser-0.3.0.apk.sha256" -> MockResponse().setBody("$apkSha  komik-browser-0.3.0.apk\n")
                "/dl/komik-browser-0.3.0.apk" -> MockResponse().setBody(Buffer().write(apkBytes))
                else -> MockResponse().setResponseCode(404)
            }
        }
        viewModel = AppViewModel(
            store = InMemoryKeyValueStore(),
            appContext = context,
            updateInstaller = installer,
            updateApiBaseUrl = base,
        )
    }

    @After fun tearDown() {
        viewModel.updateController.cancelDownload()
        server.shutdown()
        updateDir.deleteRecursively()
    }

    private fun waitFor(timeoutMs: Long = 8000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        fail("Kondisi tidak tercapai dalam ${timeoutMs}ms")
    }

    @Test fun automaticCheckShowsDialogAndUpdateDownloadsAndInstalls() {
        compose.setContent {
            KomikBrowserTheme { KomikBrowserApp(viewModel = viewModel) }
        }

        waitFor { viewModel.updateController.state.value.phase == UpdatePhase.AVAILABLE && viewModel.updateController.state.value.dialogVisible }
        compose.waitForIdle()
        compose.onNodeWithTag("update-dialog").assertExists()
        compose.onNodeWithText("Pembaruan tersedia").assertExists()
        compose.onNodeWithText("Versi ${BuildConfig.VERSION_NAME} → 0.3.0").assertExists()
        compose.onNodeWithText("Catatan rilis 0.3.0").assertExists()

        compose.onNodeWithTag("update-confirm").performClick()

        waitFor { installer.installed.size == 1 }
        waitFor { viewModel.updateController.state.value.dialogVisible.not() }
        compose.waitForIdle()
        compose.onNodeWithTag("update-dialog").assertDoesNotExist()
        val apk = installer.installed.single()
        assertEquals("komik-browser-0.3.0.apk", apk.name)
        assertTrue(apk.readBytes().contentEquals(apkBytes))
        assertEquals(UpdatePhase.READY_TO_INSTALL, viewModel.updateController.state.value.phase)
        assertEquals(0, installer.permissionOpened)
        assertFalse(updateDir.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }

    @Test fun dismissDialogKeepsBrowserUsableAndNoSecondAutoCheck() {
        compose.setContent {
            KomikBrowserTheme { KomikBrowserApp(viewModel = viewModel) }
        }
        waitFor { viewModel.updateController.state.value.phase == UpdatePhase.AVAILABLE && viewModel.updateController.state.value.dialogVisible }
        compose.waitForIdle()

        compose.onNodeWithTag("update-dismiss").performClick()

        waitFor { viewModel.updateController.state.value.dialogVisible.not() }
        compose.waitForIdle()
        compose.onNodeWithTag("update-dialog").assertDoesNotExist()
        assertEquals(UpdatePhase.AVAILABLE, viewModel.updateController.state.value.phase)
        assertEquals(1, server.requestCount)
        viewModel.updateController.checkAutomatically()
        Thread.sleep(150)
        assertEquals(1, server.requestCount)
    }

    private class RecordingInstaller : UpdateInstaller {
        val installed = mutableListOf<File>()
        var permissionOpened = 0
        var allowed = true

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
