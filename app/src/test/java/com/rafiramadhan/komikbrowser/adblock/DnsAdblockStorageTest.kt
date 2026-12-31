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
        assertEquals(emptyList<String>(), defaults.filterUrls)
        assertEquals("", defaults.customBlockRules)
        assertEquals("", defaults.customAllowRules)
        assertFalse(defaults.autoUpdateFilters)

        val config = AdblockConfig(
            dohUrl = "https://dns.example/dns-query",
            enabled = true,
            strictMode = true,
            trackerBlockingMode = TrackerBlockingMode.AGGRESSIVE,
            filterUrls = listOf("https://list.example/a.txt", "https://list.example/b.txt"),
            customBlockRules = "||iklan.example^",
            customAllowRules = "@@||situs.example^",
            autoUpdateFilters = true,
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

    @Test fun legacyFilterKeysMigrateIntoRuleFields() {
        store.putString(
            DnsAdblockStorage.CONFIG_KEY,
            """{"dohUrl":"https://dns.example/dns-query","enabled":true,"strictMode":false,"filterText":"||iklan.test^","filterUrls":["https://list.test/hosts.txt"]}""",
        )
        val loaded = storage.loadConfig()
        assertEquals("https://dns.example/dns-query", loaded.dohUrl)
        assertTrue(loaded.enabled)
        assertEquals("||iklan.test^", loaded.customBlockRules)
        assertEquals(listOf("https://list.test/hosts.txt"), loaded.filterUrls)
    }

    @Test fun ruleFieldsSurviveMissingOrCorruptValues() {
        store.putString(
            DnsAdblockStorage.CONFIG_KEY,
            """{"dohUrl":"https://dns.example/dns-query","filterUrls":"bukan-array","customBlockRules":5}""",
        )
        val loaded = storage.loadConfig()
        assertEquals(emptyList<String>(), loaded.filterUrls)
        assertEquals("", loaded.customBlockRules)
    }

    @Test fun legacyBrowserSettingsMigrateOnceIntoAdblockConfig() {
        assertTrue(storage.migrateLegacyBrowserSettings("https://my.ublockdns.com/profil", true))
        val migrated = storage.loadConfig()
        assertEquals("https://my.ublockdns.com/profil", migrated.dohUrl)
        assertTrue(migrated.enabled)

        assertFalse(storage.migrateLegacyBrowserSettings("https://dns.other/dns-query", false))
        assertEquals("https://my.ublockdns.com/profil", storage.loadConfig().dohUrl)
        assertTrue(storage.loadConfig().enabled)
    }

    @Test fun migrationDoesNothingWithoutLegacyValuesOrWhenConfigExists() {
        assertFalse(storage.migrateLegacyBrowserSettings("", false))
        assertEquals("", storage.loadConfig().dohUrl)

        storage.saveConfig(AdblockConfig(dohUrl = "https://dns.keep/dns-query"))
        assertFalse(storage.migrateLegacyBrowserSettings("https://dns.old/dns-query", true))
        assertEquals("https://dns.keep/dns-query", storage.loadConfig().dohUrl)
        assertFalse(storage.loadConfig().enabled)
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
