package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.rafiramadhan.komikbrowser.browser.BrowserTab
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.translator.ImageItemStatus
import com.rafiramadhan.komikbrowser.translator.PageImage
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.ui.BrowserNavigationPersistenceTest.Companion.testImageBytes
import com.rafiramadhan.komikbrowser.ui.BrowserNavigationPersistenceTest.CountingWebView
import com.rafiramadhan.komikbrowser.ui.BrowserNavigationPersistenceTest.FakeGateway
import com.rafiramadhan.komikbrowser.ui.BrowserNavigationPersistenceTest.FakeImageLoader
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TranslationBackgroundContinuityTest {
    @get:Rule val compose = createComposeRule()

    private data class Harness(
        val vm: AppViewModel,
        val gateway: FakeGateway,
        val views: MutableList<CountingWebView>,
    )

    private fun launch(): Harness {
        val store = InMemoryKeyValueStore()
        AppSettingsStore(store).save(
            BrowserSettings(
                ai = AiSettings(apiKey = "k", model = "vision-model", baseUrl = "https://ai.test/v1"),
            ),
        )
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

    private fun openLoadedPage(h: Harness, url: String): String {
        val tabId = h.vm.browserController.tabs.value.activeTabId!!
        compose.runOnIdle { h.vm.browserController.navigate(tabId, url) }
        compose.waitForIdle()
        compose.runOnIdle {
            h.vm.browserController.onPageStarted(tabId, url)
            h.vm.browserController.onPageFinished(tabId, url, "Komik Bab 1")
        }
        compose.waitForIdle()
        return tabId
    }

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

    private fun activeTab(vm: AppViewModel): BrowserTab = vm.browserController.tabs.value.activeTab!!

    private fun startTextAndImages(controller: PageTranslationController, url: String) {
        controller.onTextBlocks(listOf("Halo", "Dunia"))
        controller.onImages(
            listOf(
                PageImage(src = "https://img.test/1.png", width = 200, height = 200, key = "k1"),
                PageImage(src = "https://img.test/2.png", width = 200, height = 200, key = "k2"),
            ),
        )
        controller.translateText()
        controller.translateVisibleImages(referer = url)
    }

    @Test fun translationKeepsRunningInTabAWhileTabBAndSettingsAreOpen() {
        val h = launch()
        val urlA = "https://komik.test/ch-1"
        val tabA = openLoadedPage(h, urlA)
        val viewA = h.views.single()
        val sessionA = h.vm.translationSessions.sessionFor(tabA)
        compose.runOnIdle { h.vm.translationSessions.onTabActivated(tabA) }

        val pageGate = CompletableDeferred<Unit>()
        val imageGate = CompletableDeferred<Unit>()
        h.gateway.pageGate = pageGate
        h.gateway.imageGate = imageGate
        compose.runOnIdle { startTextAndImages(sessionA.controller, urlA) }
        waitFor("job Tab A berjalan", debug = { sessionA.controller.state.value.toString() }) {
            val st = sessionA.controller.state.value
            st.isLoading && st.imageBatchRunning && h.gateway.pageCalls.size == 1
        }

        // Buka Tab B (New Tab) lewat tombol Home, lalu masuk ke route Settings.
        compose.onNodeWithTag("nav-home").performClick()
        compose.waitForIdle()
        val tabB = h.vm.browserController.tabs.value.activeTabId!!
        assertTrue(tabB != tabA)
        assertTrue(compose.onNodeWithTag("new-tab-content").fetchSemanticsNode().let { true })

        compose.onNodeWithTag("menu-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("menu-settings").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("topbar-back").assertExists()
        assertEquals(tabB, h.vm.browserController.tabs.value.activeTabId)

        // Pindah tab & route tidak membatalkan job Tab A.
        val during = sessionA.controller.state.value
        assertTrue(during.isLoading)
        assertTrue(during.imageBatchRunning)
        assertNull(during.error)
        assertEquals(1, h.gateway.pageCalls.size)
        assertEquals(setOf(tabA), h.vm.translationSessions.translatingTabIds())

        // Fake gateway selesai saat pengguna masih di Tab B + Settings.
        pageGate.complete(Unit)
        imageGate.complete(Unit)
        waitFor(
            "terjemahan Tab A selesai di latar",
            debug = { sessionA.controller.state.value.toString() + " | B=" + h.vm.translationSessions.sessionFor(tabB).controller.state.value },
        ) {
            val st = sessionA.controller.state.value
            st.translations != null && st.applied && !st.isLoading && !st.imageBatchRunning &&
                st.imageItems.size == 2 && st.imageItems.all { it.status == ImageItemStatus.DONE }
        }
        compose.waitForIdle()

        val finished = sessionA.controller.state.value
        assertEquals(listOf("Halo terjemahan", "Dunia terjemahan"), finished.translations!!.map { it.translated })
        assertEquals(2, finished.imageProgressDone)
        assertEquals(0, finished.imageProgressFailed)
        assertEquals(listOf("Halo", "Dunia"), finished.textBlocks)
        assertFalse(sessionA.pendingDomApply)
        val stateB = h.vm.translationSessions.sessionFor(tabB).controller.state.value
        assertNull(stateB.translations)
        assertTrue(stateB.textBlocks.isEmpty())
        assertTrue(stateB.imageItems.isEmpty())
        assertFalse(stateB.applied)

        // Hasil diterapkan ke WebView Tab A lewat WebViewBridge walau Tab A tidak aktif.
        assertTrue(viewA.scripts.any { it.contains("data-kb-tr") })
        assertTrue(viewA.scripts.any { it.contains("kb-tr-overlay-root") })
        assertEquals(1, h.gateway.pageCalls.size)

        // Kembali ke Tab A: sesi yang sama, progres selesai tidak di-reset/restart.
        compose.onNodeWithTag("topbar-back").performClick()
        compose.waitForIdle()
        compose.runOnIdle { h.vm.browserController.selectTab(tabA) }
        compose.waitForIdle()
        assertSame(sessionA, h.vm.translationSessions.sessionFor(tabA))
        assertEquals(1, h.gateway.pageCalls.size)
        val returned = sessionA.controller.state.value
        assertTrue(returned.applied)
        assertEquals(listOf("Halo terjemahan", "Dunia terjemahan"), returned.translations!!.map { it.translated })
        assertTrue(returned.imageItems.all { it.status == ImageItemStatus.DONE })
        assertFalse(returned.isLoading)

        // Tutup Tab A -> sesi & job dibersihkan.
        compose.runOnIdle { h.vm.browserController.closeTab(tabA) }
        waitFor("sesi Tab A dibersihkan") { !h.vm.translationSessions.sessionIds().contains(tabA) }
        assertFalse(h.vm.translationSessions.translatingTabIds().contains(tabA))
    }

    @Test fun closingTranslatingTabCancelsJobCleanly() {
        val h = launch()
        val urlA = "https://komik.test/ch-2"
        val tabA = openLoadedPage(h, urlA)
        val sessionA = h.vm.translationSessions.sessionFor(tabA)
        compose.runOnIdle { h.vm.translationSessions.onTabActivated(tabA) }
        val gate = CompletableDeferred<Unit>()
        h.gateway.pageGate = gate
        compose.runOnIdle {
            sessionA.controller.onTextBlocks(listOf("Halo"))
            sessionA.controller.translateText()
        }
        waitFor("job teks Tab A berjalan") { sessionA.controller.state.value.isLoading }
        assertEquals(1, h.gateway.pageCalls.size)
        assertTrue(h.vm.translationSessions.translatingTabIds().contains(tabA))

        compose.runOnIdle { h.vm.browserController.closeTab(tabA) }
        waitFor("sesi Tab A dihapus saat tab ditutup") {
            !h.vm.translationSessions.sessionIds().contains(tabA)
        }
        gate.complete(Unit)
        compose.waitForIdle()
        Thread.sleep(150)
        compose.waitForIdle()

        assertFalse(sessionA.controller.state.value.isLoading)
        assertNull(sessionA.controller.state.value.translations)
        assertFalse(h.vm.translationSessions.translatingTabIds().contains(tabA))
        assertNotNull(activeTab(h.vm))
    }
}
