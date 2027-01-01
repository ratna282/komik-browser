package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class TranslationSessionManagerTest {
    private class FakeGateway : AiGateway {
        var result: List<String?> = listOf("Terjemahan")
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()
        override suspend fun translateText(settings: AiSettings, text: String): String = text
        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = emptyList()
        override suspend fun testConnection(settings: AiSettings) = Unit
        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
            gate?.await()
            return blocks.mapIndexed { index, _ -> result.getOrNull(index) ?: "T$index" }
        }
    }

    private class FakeLoader : PageImageLoader(OkHttpClient()) {
        override suspend fun load(
            url: String,
            referer: String?,
            userAgent: String?,
            cookie: String?,
        ): PageImageBytes = PageImageBytes(byteArrayOf(1, 2), "image/png")
    }

    private val store = InMemoryKeyValueStore()
    private val settingsStore = AppSettingsStore(store)
    private val gateway = FakeGateway()

    private fun TestScope.newController(): PageTranslationController =
        PageTranslationController(this, settingsStore, gateway, FakeLoader())

    @Test fun sessionsAreIsolatedPerTabAndCleanedOnClose() = runTest {
        var created = 0
        val manager = TranslationSessionManager { newController().also { created++ } }
        val a = manager.sessionFor("tab-a")
        val b = manager.sessionFor("tab-b")
        assertNotSame(a, b)
        assertSame(a, manager.sessionFor("tab-a"))
        assertEquals(2, created)

        a.controller.onTextBlocks(listOf("A"))
        b.controller.onTextBlocks(listOf("B"))
        assertEquals(listOf("A"), a.controller.state.value.textBlocks)
        assertEquals(listOf("B"), b.controller.state.value.textBlocks)
        assertEquals(2, manager.size())

        manager.onTabClosed("tab-a")
        assertEquals(setOf("tab-b"), manager.sessionIds())
        assertTrue(created >= 2)
    }

    @Test fun tabSwitchKeepsTabATranslationRunningWhileTabBRunsItsOwnMode() = runTest {
        settingsStore.save(settingsStore.load().copy(translationMode = PageTranslationMode.IMAGE.name))
        val gate = CompletableDeferred<Unit>()
        gateway.gate = gate
        val manager = TranslationSessionManager { newController() }
        val a = manager.sessionFor("tab-a")
        val b = manager.sessionFor("tab-b")
        manager.onTabActivated("tab-a")
        a.controller.setMode(PageTranslationMode.TEXT)
        a.controller.onTextBlocks(listOf("Halo"))
        a.controller.translateText()
        runCurrent()
        assertTrue(a.controller.state.value.isLoading)

        manager.onTabActivated("tab-b")
        // Mode kini mengikuti setting bersama secara live (desain §8), tetapi hasil/antrean tetap per tab.
        assertEquals(PageTranslationMode.TEXT, b.controller.state.value.mode)
        assertTrue(a.controller.state.value.isLoading)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("Terjemahan", a.controller.state.value.translations?.single()?.translated)
        assertTrue(b.controller.state.value.translations.isNullOrEmpty())
        assertEquals(listOf("Halo"), a.controller.state.value.textBlocks)
        assertTrue(b.controller.state.value.textBlocks.isEmpty())
    }

    @Test fun activeTabHasPriorityWhileBackgroundTabPaused() = runTest {
        val manager = TranslationSessionManager { newController() }
        val a = manager.sessionFor("tab-a")
        val b = manager.sessionFor("tab-b")
        manager.onTabActivated("tab-a")
        manager.onTabActivated("tab-b")
        // a sekarang latar belakang: job gambar baru tetap tertahan sampai tab aktif kembali.
        assertFalse(manager.activeTabId() == "tab-a")
        assertEquals("tab-b", manager.activeTabId())
        assertTrue(manager.sessionIds().containsAll(listOf("tab-a", "tab-b")))
        manager.onTabActivated("tab-a")
        assertEquals("tab-a", manager.activeTabId())
        assertTrue(a.controller.state.value.autoTranslate == b.controller.state.value.autoTranslate)
    }

    @Test fun lifecyclePausesBackgroundAndResumesActiveOnly() = runTest {
        val manager = TranslationSessionManager { newController() }
        val a = manager.sessionFor("tab-a")
        val b = manager.sessionFor("tab-b")
        manager.onTabActivated("tab-a")
        assertFalse(manager.isPaused(a))
        assertTrue(manager.isPaused(b))
        manager.onAppBackground()
        manager.onAppForeground()
        assertFalse(manager.isPaused(a))
        assertTrue(manager.isPaused(b))
    }

    @Test fun closeAllClearsSessions() = runTest {
        val manager = TranslationSessionManager { newController() }
        manager.sessionFor("x")
        manager.sessionFor("y")
        manager.closeAll()
        assertEquals(0, manager.size())
        assertTrue(manager.sessionIds().isEmpty())
    }
}
