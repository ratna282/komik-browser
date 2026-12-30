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

    @Test fun isCaseInsensitiveAndTrimsTrailingDot() {
        assertTrue(BuiltInBlocklist.isBlockedHost("DoubleClick.Net.", TrackerBlockingMode.NORMAL))
        assertTrue(BuiltInBlocklist.isBlockedHost("  ADS.DOUBLECLICK.NET ", TrackerBlockingMode.AGGRESSIVE))
    }
}
