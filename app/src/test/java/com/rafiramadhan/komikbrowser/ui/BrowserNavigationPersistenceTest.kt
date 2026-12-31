package com.rafiramadhan.komikbrowser.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.webkit.ValueCallback
import android.webkit.WebView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.rafiramadhan.komikbrowser.browser.BrowserTab
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.translator.AiGateway
import com.rafiramadhan.komikbrowser.translator.PageImage
import com.rafiramadhan.komikbrowser.translator.PageImageBytes
import com.rafiramadhan.komikbrowser.translator.PageImageLoader
import com.rafiramadhan.komikbrowser.translator.TranslationBlock
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import kotlinx.coroutines.CompletableDeferred
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BrowserNavigationPersistenceTest {
    @get:Rule val compose = createComposeRule()

    internal class CountingWebView(context: Context) : WebView(context) {
        var loadUrlCount = 0
        val scripts = mutableListOf<String>()

        override fun loadUrl(url: String, additionalHttpHeaders: MutableMap<String, String>) {
            loadUrlCount++
            super.loadUrl(url, additionalHttpHeaders)
        }

        override fun evaluateJavascript(script: String, resultCallback: ValueCallback<String>?) {
            scripts += script
            super.evaluateJavascript(script, resultCallback)
        }
    }

    internal class FakeGateway : AiGateway {
        var pageGate: CompletableDeferred<Unit>? = null
        var imageGate: CompletableDeferred<Unit>? = null
        var pageResult: List<String?> = listOf("Halo terjemahan", "Dunia terjemahan")
        val pageCalls = mutableListOf<List<String>>()
        val imageCalls = mutableListOf<String>()

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()
        override suspend fun translateText(settings: AiSettings, text: String): String = text
        override suspend fun testConnection(settings: AiSettings) = Unit
        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
            pageCalls += blocks
            pageGate?.await()
            return pageResult
        }

        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> {
            imageCalls += mimeType
            imageGate?.await()
            return listOf(
                TranslationBlock(
                    rect = com.rafiramadhan.komikbrowser.translator.BlockRect(0.1f, 0.1f, 0.5f, 0.3f),
                    original = "Teks",
                    translated = "Teks ID",
                ),
            )
        }
    }

    internal class FakeImageLoader : PageImageLoader(OkHttpClient()) {
        override suspend fun load(
            url: String,
            referer: String?,
            userAgent: String?,
            cookie: String?,
        ): PageImageBytes = PageImageBytes(testImageBytes(), "image/png")
    }

    internal companion object {
        fun testImageBytes(): ByteArray {
            val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val paint = android.graphics.Paint().apply { color = Color.BLACK }
            for (i in 0 until 6) {
                canvas.drawRect(
                    (i * 32).toFloat(),
                    (i * 32).toFloat(),
                    (i * 32 + 36).toFloat(),
                    (i * 32 + 36).toFloat(),
                    paint,
                )
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        }
    }

    internal data class Harness(
        val vm: AppViewModel,
        val gateway: FakeGateway,
        val views: MutableList<CountingWebView>,
    )

    private fun launch(configure: (BrowserSettings) -> BrowserSettings = { it }): Harness {
        val store = InMemoryKeyValueStore()
        val base = BrowserSettings(
            ai = AiSettings(apiKey = "k", model = "vision-model", baseUrl = "https://ai.test/v1"),
        )
        AppSettingsStore(store).save(configure(base))
        val gateway = FakeGateway()
        val views = mutableListOf<CountingWebView>()
        val vm = AppViewModel(
            store = store,
            aiGateway = gateway,
            imageLoader = FakeImageLoader(),
            webViewFactory = { context -> CountingWebView(context).also { views += it } },
        )
        compose.setContent { KomikBrowserTheme { KomikBrowserApp(viewModel = vm) } }
        compose.waitForIdle()
        return Harness(vm, gateway, views)
    }

    private fun openLoadedPage(h: Harness, url: String = "https://komik.test/ch-1"): Pair<String, CountingWebView> {
        val tabId = h.vm.browserController.tabs.value.activeTabId!!
        compose.runOnIdle { h.vm.browserController.navigate(tabId, url) }
        compose.waitForIdle()
        compose.runOnIdle {
            h.vm.browserController.onPageStarted(tabId, url)
            h.vm.browserController.onPageFinished(tabId, url, "Komik Bab 1")
        }
        compose.waitForIdle()
        val view = h.views.single()
        return tabId to view
    }

    private fun openMenuItem(tag: String) {
        compose.onNodeWithTag("menu-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun back() {
        compose.onNodeWithTag("topbar-back").performClick()
        compose.waitForIdle()
    }

    private fun activeTab(vm: AppViewModel): BrowserTab = vm.browserController.tabs.value.activeTab!!

    private fun waitFor(label: String, timeoutMs: Long = 10_000, debug: (() -> String)? = null, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > end) {
                throw AssertionError("Timeout menunggu: $label :: " + (debug?.invoke() ?: ""))
            }
            compose.waitForIdle()
            Thread.sleep(25)
        }
    }

    @Test fun returningFromSettingsAdblockAndHistoryKeepsWebViewScrollAndTranslations() {
        val h = launch()
        val (tabId, view) = openLoadedPage(h)

        compose.runOnIdle { h.vm.browserController.setScrollY(tabId, 420) }
        val session = h.vm.translationSessions.sessionFor(tabId)
        compose.runOnIdle { h.vm.translationSessions.onTabActivated(tabId) }
        compose.runOnIdle {
            session.controller.onTextBlocks(listOf("Halo", "Dunia"))
            session.controller.onImages(
                listOf(PageImage(src = "https://img.test/1.png", width = 200, height = 200, key = "k1")),
            )
            session.controller.translateText()
            session.controller.translateVisibleImages(referer = "https://komik.test/ch-1")
        }
        waitFor("terjemahan selesai", debug = { session.controller.state.value.toString() }) {
            val st = session.controller.state.value
            st.translations != null && st.applied && !st.isLoading &&
                !st.imageBatchRunning &&
                st.imageItems.isNotEmpty() && st.imageItems.all { it.status.name == "DONE" }
        }

        // Buka menu -> Pengaturan -> Blokir Iklan & Pelacak -> kembali -> Riwayat -> kembali.
        openMenuItem("menu-settings")
        compose.onNodeWithTag("settings-adblock").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("adblock-tracker-screen").assertExists()
        back()
        back()

        openMenuItem("menu-history")
        compose.waitForIdle()
        back()

        // Halaman tidak pernah dimuat ulang dan WebView yang sama tetap dipakai.
        assertEquals(1, view.loadUrlCount)
        assertEquals(1, h.views.size)
        assertEquals("https://komik.test/ch-1", activeTab(h.vm).url)
        assertEquals(420, activeTab(h.vm).scrollY)

        val st = session.controller.state.value
        assertNotNull(st.translations)
        assertEquals(listOf("Halo terjemahan", "Dunia terjemahan"), st.translations!!.map { it.translated })
        assertTrue(st.applied)
        assertTrue(st.imageItems.isNotEmpty())
        assertTrue(st.imageItems.all { it.status.name == "DONE" })
        assertFalse(session.pendingDomApply)

        // DOM terjemahan & overlay gambar benar-benar diterapkan lewat WebViewBridge, bukan hilang.
        assertTrue(view.scripts.any { it.contains("data-kb-tr") })
        assertTrue(view.scripts.any { it.contains("kb-tr-overlay-root") })
    }
}
