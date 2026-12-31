package com.rafiramadhan.komikbrowser.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppSettingsStoreTest {
    @Test fun loadReturnsDefaultsWhenStoreEmpty() {
        val store = AppSettingsStore(InMemoryKeyValueStore())
        assertEquals(BrowserSettings(), store.load())
        assertEquals("duckduckgo", store.load().searchEngineId)
        assertEquals("http://192.168.2.1:20130/v1", store.load().ai.baseUrl)
        assertEquals("plan", store.load().ai.model)
        assertEquals("Indonesia", store.load().ai.targetLanguage)
        assertNull(store.load().activeProxyId)
    }

    @Test fun roundTripsAllFields() {
        val kv = InMemoryKeyValueStore()
        val store = AppSettingsStore(kv)
        val settings = BrowserSettings(
            searchEngineId = "bing",
            ai = AiSettings(
                baseUrl = "http://10.0.0.2:8080/v1",
                apiKey = "rahasia",
                model = "mimo-v2.5",
                targetLanguage = "Inggris",
                styleInstruction = "bahasa gaul",
            ),
            dohUrl = "https://dns.ublockdns.com/dns-query",
            adblockEnabled = true,
            activeProxyId = "p1",
            proxyEnabled = true,
            autoTranslatePages = true,
            internalDnsEnabled = true,
            themeMode = "amoled",
            dynamicColor = true,
            showTabStrip = false,
        )

        store.save(settings)

        assertEquals(settings, store.load())
        val raw = kv.getString("browser_settings_v1")
        assertTrue(raw!!.contains("\"ai\""))
    }

    @Test fun roundTripsNullActiveProxyId() {
        val store = AppSettingsStore(InMemoryKeyValueStore())
        val settings = BrowserSettings(activeProxyId = null, proxyEnabled = false)

        store.save(settings)

        assertEquals(settings, store.load())
    }

    @Test fun corruptJsonFallsBackToDefaults() {
        val kv = InMemoryKeyValueStore()
        kv.putString("browser_settings_v1", "{rusak")
        assertEquals(BrowserSettings(), AppSettingsStore(kv).load())
    }

    @Test fun nonObjectJsonFallsBackToDefaults() {
        val kv = InMemoryKeyValueStore()
        kv.putString("browser_settings_v1", "[1,2,3]")
        assertEquals(BrowserSettings(), AppSettingsStore(kv).load())
    }

    @Test fun missingFieldsKeepTheirDefaults() {
        val kv = InMemoryKeyValueStore()
        kv.putString("browser_settings_v1", """{"searchEngineId":"brave"}""")
        val loaded = AppSettingsStore(kv).load()
        assertEquals(BrowserSettings(searchEngineId = "brave"), loaded)
    }

    @Test fun partialAiObjectKeepsAiDefaults() {
        val kv = InMemoryKeyValueStore()
        kv.putString("browser_settings_v1", """{"ai":{"model":"lain"}}""")
        val loaded = AppSettingsStore(kv).load()
        assertEquals(AiSettings(model = "lain"), loaded.ai)
    }
}
