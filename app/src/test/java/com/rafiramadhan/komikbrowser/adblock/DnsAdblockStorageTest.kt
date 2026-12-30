package com.rafiramadhan.komikbrowser.adblock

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
class DnsAdblockStorageTest {
    private val store = InMemoryKeyValueStore()
    private val storage = DnsAdblockStorage(store)

    @Test fun defaultConfigAndRoundTrip() {
        val defaults = storage.loadConfig()
        assertFalse(defaults.enabled)
        assertFalse(defaults.strictMode)
        assertEquals("", defaults.dohUrl)
        assertEquals(TrackerBlockingMode.NORMAL, defaults.trackerBlockingMode)

        val config = AdblockConfig(
            dohUrl = "https://dns.example/dns-query",
            enabled = true,
            strictMode = true,
            trackerBlockingMode = TrackerBlockingMode.AGGRESSIVE,
        )
        storage.saveConfig(config)
        assertEquals(config, DnsAdblockStorage(store).loadConfig())
    }

    @Test fun legacyTrackerBooleanMigratesToMode() {
        store.putString(
            DnsAdblockStorage.CONFIG_KEY,
            """{"dohUrl":"https://dns.example/dns-query","trackerBlockingEnabled":false}""",
        )
        assertEquals(TrackerBlockingMode.INACTIVE, storage.loadConfig().trackerBlockingMode)

        store.putString(
            DnsAdblockStorage.CONFIG_KEY,
            """{"dohUrl":"https://dns.example/dns-query","trackerBlockingEnabled":true}""",
        )
        assertEquals(TrackerBlockingMode.NORMAL, storage.loadConfig().trackerBlockingMode)
    }

    @Test fun legacyFilterKeysAreIgnored() {
        store.putString(
            DnsAdblockStorage.CONFIG_KEY,
            """{"dohUrl":"https://dns.example/dns-query","enabled":true,"strictMode":false,"filterText":"||iklan.test^","filterUrls":["https://list.test/hosts.txt"]}""",
        )
        val loaded = storage.loadConfig()
        assertEquals("https://dns.example/dns-query", loaded.dohUrl)
        assertTrue(loaded.enabled)
    }

    @Test fun corruptConfigFallsBackToDefaults() {
        store.putString(DnsAdblockStorage.CONFIG_KEY, "{rusak")
        val config = storage.loadConfig()
        assertEquals(AdblockConfig(), config)
    }

    @Test fun whitelistDeduplicatesAndPersists() {
        storage.saveWhitelist(listOf("a.test", "b.test", "a.test"))
        assertEquals(listOf("a.test", "b.test"), DnsAdblockStorage(store).whitelist())
        store.putString(DnsAdblockStorage.WHITELIST_KEY, "{rusak")
        assertTrue(storage.whitelist().isEmpty())
    }

    @Test fun blockedCountPersistsAndClampsNegative() {
        assertEquals(0, storage.blockedCount())
        storage.saveBlockedCount(5)
        assertEquals(5, DnsAdblockStorage(store).blockedCount())
        storage.saveBlockedCount(-3)
        assertEquals(0, storage.blockedCount())
        store.putString(DnsAdblockStorage.BLOCKED_COUNT_KEY, "abc")
        assertEquals(0, storage.blockedCount())
    }
}
