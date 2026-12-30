package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UblockFilterMatcherTest {
    @Test fun matchesUblockDomainAndSubdomains() {
        val rules = UblockFilterMatcher.compile(
            """
            ! komentar
            [Adblock Plus 2.0]
            # komentar lain
            ||ads.example.com^
            ||tracker.test^${'$'}third-party
            """.trimIndent(),
        )
        assertTrue(UblockFilterMatcher.matches(rules, "ads.example.com"))
        assertTrue(UblockFilterMatcher.matches(rules, "cdn.ads.example.com"))
        assertTrue(UblockFilterMatcher.matches(rules, "tracker.test"))
        assertFalse(UblockFilterMatcher.matches(rules, "example.com"))
        assertFalse(UblockFilterMatcher.matches(rules, "notads.example.com"))
        assertFalse(UblockFilterMatcher.matches(rules, "bukan-tracker.test"))
    }

    @Test fun parsesHostsFormatAndSkipsLocalhostEntries() {
        val rules = UblockFilterMatcher.compile(
            """
            0.0.0.0 iklan.test
            127.0.0.1 sub.iklan.test
            :: ad.test
            127.0.0.1 localhost
            0.0.0.0 0.0.0.0
            """.trimIndent(),
        )
        assertTrue(UblockFilterMatcher.matches(rules, "iklan.test"))
        assertTrue(UblockFilterMatcher.matches(rules, "sub.iklan.test"))
        assertTrue(UblockFilterMatcher.matches(rules, "ad.test"))
        assertFalse(UblockFilterMatcher.matches(rules, "localhost"))
        assertFalse(UblockFilterMatcher.matches(rules, "bukan.test"))
    }

    @Test fun allowRuleOverridesBlockRule() {
        val rules = UblockFilterMatcher.compile(
            """
            ||example.com^
            @@||aman.example.com^
            """.trimIndent(),
        )
        assertTrue(UblockFilterMatcher.matches(rules, "example.com"))
        assertFalse(UblockFilterMatcher.matches(rules, "aman.example.com"))
        assertFalse(UblockFilterMatcher.matches(rules, "sub.aman.example.com"))
    }

    @Test fun blankAndInvalidHostsNeverMatch() {
        val rules = UblockFilterMatcher.compile("\n||bukan domain^\n||\n")
        assertFalse(UblockFilterMatcher.matches(rules, ""))
        assertFalse(UblockFilterMatcher.matches(rules, "   "))
        assertFalse(UblockFilterMatcher.matches(rules, "a.test"))
    }
}
