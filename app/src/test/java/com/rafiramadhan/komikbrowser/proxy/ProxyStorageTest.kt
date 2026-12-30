package com.rafiramadhan.komikbrowser.proxy

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProxyStorageTest {
    private val kv = InMemoryKeyValueStore()
    private val storage = ProxyStorage(kv)

    @Test fun emptyStoreReturnsDisabledDefaults() {
        val loaded = storage.load()
        assertFalse(loaded.enabled)
        assertEquals(ProxyType.HTTP, loaded.type)
        assertEquals("", loaded.host)
        assertEquals(0, loaded.port)
        assertEquals(emptyList<String>(), loaded.bypassList)
        assertFalse(loaded.proxyAiRequests)
        assertFalse(loaded.proxyDohRequests)
    }

    @Test fun roundTripsAllFields() {
        val settings = ProxySettings(
            enabled = true,
            type = ProxyType.SOCKS5,
            host = "10.0.0.2",
            port = 1080,
            username = "u",
            password = "p",
            bypassList = listOf("*.local", "situs.test"),
            proxyAiRequests = true,
            proxyDohRequests = true,
            activeProxyId = "p1",
        )
        storage.save(settings)
        assertEquals(settings, ProxyStorage(kv).load())
        val raw = kv.getString(ProxyStorage.KEY)!!
        assertTrue(raw.contains("proxy_config_v1").not())
        assertTrue(raw.contains("bypassList"))
    }

    @Test fun corruptConfigFallsBackToOffWithoutCrashing() {
        kv.putString(ProxyStorage.KEY, "{rusak")
        assertFalse(storage.load().enabled)
        assertEquals("", storage.load().host)

        kv.putString(ProxyStorage.KEY, "[1,2,3]")
        assertFalse(storage.load().enabled)
    }

    @Test fun migratesLegacyBrowserSettingsAndActiveProxyOnce() {
        kv.putString("browser_settings_v1", """{"proxyEnabled":true,"activeProxyId":"p1"}""")
        ProxyStore(kv).save(
            ProxyConfig(
                id = "p1",
                name = "Satu",
                type = ProxyType.SOCKS5,
                host = "10.0.0.2",
                port = 1080,
                username = "u",
                password = "p",
            ),
        )
        val loaded = storage.load()
        assertTrue(loaded.enabled)
        assertEquals(ProxyType.SOCKS5, loaded.type)
        assertEquals("10.0.0.2", loaded.host)
        assertEquals(1080, loaded.port)
        assertEquals("u", loaded.username)
        assertEquals("p", loaded.password)
        assertEquals("p1", loaded.activeProxyId)
    }

    @Test fun legacyMigrationWithoutUsableProxyStaysOff() {
        kv.putString("browser_settings_v1", """{"proxyEnabled":true,"activeProxyId":"hilang"}""")
        assertFalse(storage.load().enabled)

        kv.putString("browser_settings_v1", "{rusak")
        assertFalse(storage.load().enabled)
    }

    @Test fun existingConfigWinsOverLegacyMigration() {
        kv.putString("browser_settings_v1", """{"proxyEnabled":true,"activeProxyId":"p1"}""")
        ProxyStore(kv).save(ProxyConfig("p1", "Satu", ProxyType.HTTP, "10.0.0.2", 8080))
        storage.save(ProxySettings(enabled = false, host = "baru.test", port = 3128))
        val loaded = storage.load()
        assertFalse(loaded.enabled)
        assertEquals("baru.test", loaded.host)
    }
}
