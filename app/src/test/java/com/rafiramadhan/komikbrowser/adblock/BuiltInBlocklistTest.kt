package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInBlocklistTest {
    @Test fun normalModeBlocksCoreAdHostsOnly() {
        assertTrue(BuiltInBlocklist.isBlockedHost("doubleclick.net", TrackerBlockingMode.NORMAL))
        assertTrue(BuiltInBlocklist.isBlockedHost("ads.doubleclick.net", TrackerBlockingMode.NORMAL))
        assertTrue(BuiltInBlocklist.isBlockedHost("connect.facebook.net", TrackerBlockingMode.NORMAL) == false)
        assertFalse(BuiltInBlocklist.isBlockedHost("www.google-analytics.com", TrackerBlockingMode.NORMAL))
        assertFalse(BuiltInBlocklist.isBlockedHost("scorecardresearch.com", TrackerBlockingMode.NORMAL))
    }

    @Test fun aggressiveModeAlsoBlocksTrackersAndAdSubdomainPatterns() {
        assertTrue(BuiltInBlocklist.isBlockedHost("www.google-analytics.com", TrackerBlockingMode.AGGRESSIVE))
        assertTrue(BuiltInBlocklist.isBlockedHost("scorecardresearch.com", TrackerBlockingMode.AGGRESSIVE))
        assertTrue(BuiltInBlocklist.isBlockedHost("connect.facebook.net", TrackerBlockingMode.AGGRESSIVE))
        assertTrue(BuiltInBlocklist.isBlockedHost("ads.example.com", TrackerBlockingMode.AGGRESSIVE))
        assertTrue(BuiltInBlocklist.isBlockedHost("analytics.example.com", TrackerBlockingMode.AGGRESSIVE))
        assertFalse(BuiltInBlocklist.isBlockedHost("ads.example.com", TrackerBlockingMode.NORMAL))
    }

    @Test fun inactiveModeBlocksNothing() {
        assertFalse(BuiltInBlocklist.isBlockedHost("doubleclick.net", TrackerBlockingMode.INACTIVE))
        assertFalse(BuiltInBlocklist.isBlockedHost("www.google-analytics.com", TrackerBlockingMode.INACTIVE))
    }

    @Test fun neverBlocksLookalikesOrNormalSites() {
        for (mode in TrackerBlockingMode.entries) {
            assertFalse("mode=$mode", BuiltInBlocklist.isBlockedHost("notdoubleclick.net", mode))
            assertFalse("mode=$mode", BuiltInBlocklist.isBlockedHost("doubleclick.net.evil.test", mode))
            assertFalse("mode=$mode", BuiltInBlocklist.isBlockedHost("example.com", mode))
            assertFalse("mode=$mode", BuiltInBlocklist.isBlockedHost("", mode))
        }
    }

    @Test fun normalModeBlocksComicSiteAdPopupAndRedirectNetworks() {
        for (host in listOf(
            "propellerads.com",
            "popads.net",
            "popcash.net",
            "adsterra.com",
            "highperformanceformat.com",
            "profitableratecpm.com",
            "onclickads.net",
            "clickadu.com",
            "hilltopads.net",
            "exoclick.com",
            "juicyads.com",
            "trafficjunky.net",
            "adcash.com",
        )) {
            assertTrue(host, BuiltInBlocklist.isBlockedHost(host, TrackerBlockingMode.NORMAL))
        }
    }

    @Test fun commonContentCdnAndFirstPartyHostsStaySafe() {
        for (host in listOf(
            "cdn.jsdelivr.net",
            "i.imgur.com",
            "cdn.myanimelist.net",
            "img.komik.test",
            "s0.mangadex.org",
            "blogger.googleusercontent.com",
            "cdn.cloudflare.net",
        )) {
            for (mode in TrackerBlockingMode.entries) {
                assertFalse("$host mode=$mode", BuiltInBlocklist.isBlockedHost(host, mode))
            }
        }
    }

    @Test fun aggressiveModeDoesNotBlockFirstPartyTrackingLabel() {
        assertFalse(BuiltInBlocklist.isBlockedHost("tracking.ekspedisi.com", TrackerBlockingMode.AGGRESSIVE))
        assertFalse(BuiltInBlocklist.isBlockedHost("tracking.komik.test", TrackerBlockingMode.NORMAL))
        assertTrue(BuiltInBlocklist.isBlockedHost("ads.example.com", TrackerBlockingMode.AGGRESSIVE))
    }

    @Test fun isCaseInsensitiveAndTrimsTrailingDot() {
        assertTrue(BuiltInBlocklist.isBlockedHost("DoubleClick.Net.", TrackerBlockingMode.NORMAL))
        assertTrue(BuiltInBlocklist.isBlockedHost("  ADS.DOUBLECLICK.NET ", TrackerBlockingMode.AGGRESSIVE))
    }
}
