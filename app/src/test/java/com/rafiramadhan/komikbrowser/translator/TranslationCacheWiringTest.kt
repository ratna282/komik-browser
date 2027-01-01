package com.rafiramadhan.komikbrowser.translator

import android.os.Looper
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.AppViewModel
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranslationCacheWiringTest {
    private class CountingGateway : AiGateway {
        val pageCalls = mutableListOf<List<String>>()

        override suspend fun listModels(baseUrl: String, apiKey: String): List<String> = emptyList()

        override suspend fun translateText(settings: AiSettings, text: String): String = "EN-$text"

        override suspend fun translateImage(
            settings: AiSettings,
            bytes: ByteArray,
            mimeType: String,
            width: Int,
            height: Int,
        ): List<TranslationBlock> = emptyList()

        override suspend fun testConnection(settings: AiSettings) = Unit

        override suspend fun translatePageText(settings: AiSettings, blocks: List<String>): List<String?> {
            pageCalls += blocks
            return blocks.map { "EN-$it" }
        }
    }

    private class NoopLoader : PageImageLoader(OkHttpClient()) {
        override suspend fun load(url: String, referer: String?, userAgent: String?, cookie: String?): PageImageBytes =
            error("tidak dipakai")
    }

    private fun pump() {
        repeat(5) { Shadows.shadowOf(Looper.getMainLooper()).idle() }
    }

    private fun newViewModel(store: InMemoryKeyValueStore, gateway: AiGateway): AppViewModel =
        AppViewModel(store = store, aiGateway = gateway, imageLoader = NoopLoader())

    @Test fun appViewModelSessionsShareOneTranslationCache() {
        val store = InMemoryKeyValueStore()
        val gateway = CountingGateway()
        val vm = newViewModel(store, gateway)
        val a = vm.translationSessions.sessionFor("a").controller
        val b = vm.translationSessions.sessionFor("b").controller

        a.onTextBlocks(listOf("Halo", "Dunia"))
        a.translateText()
        pump()
        assertEquals(1, gateway.pageCalls.size)
        assertEquals(listOf("EN-Halo", "EN-Dunia"), a.state.value.translations?.map { it.translated })
        assertTrue(a.state.value.cacheEntryCount >= 2)

        b.onTextBlocks(listOf("Halo", "Dunia"))
        b.translateText()
        pump()

        assertEquals("sesi kedua harus memakai cache bersama", 1, gateway.pageCalls.size)
        assertEquals(listOf("EN-Halo", "EN-Dunia"), b.state.value.translations?.map { it.translated })
        assertEquals(2, b.state.value.sessionCacheHits)
        assertFalse(b.state.value.isLoading)
    }

    @Test fun clearCacheInOneSessionAffectsOtherSessions() {
        val store = InMemoryKeyValueStore()
        val gateway = CountingGateway()
        val vm = newViewModel(store, gateway)
        val a = vm.translationSessions.sessionFor("a").controller
        val b = vm.translationSessions.sessionFor("b").controller

        a.onTextBlocks(listOf("Halo"))
        a.translateText()
        pump()
        assertEquals(1, gateway.pageCalls.size)

        a.clearCache()
        assertEquals(0, a.state.value.cacheEntryCount)
        b.attachOrOpenPanel()
        assertEquals(0, b.state.value.cacheEntryCount)

        b.onTextBlocks(listOf("Halo"))
        b.translateText()
        pump()
        assertEquals("setelah cache dihapus sesi lain memanggil gateway lagi", 2, gateway.pageCalls.size)
        assertEquals(0, b.state.value.sessionCacheHits)
        assertEquals(listOf("EN-Halo"), b.state.value.translations?.map { it.translated })
    }

    @Test fun backgroundFlushPersistsSharedCacheToStore() {
        val store = InMemoryKeyValueStore()
        val gateway = CountingGateway()
        val vm = newViewModel(store, gateway)
        vm.pageTranslatorController.onTextBlocks(listOf("Halo"))
        vm.pageTranslatorController.translateText()
        pump()

        vm.onAppBackground()

        val persisted = store.getString(TranslationCache.KEY)
        assertTrue(!persisted.isNullOrBlank())
        assertTrue(TranslationCache(store).entryCount() >= 1)
    }
}
