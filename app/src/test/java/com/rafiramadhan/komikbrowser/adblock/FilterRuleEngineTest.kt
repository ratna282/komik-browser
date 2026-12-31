package com.rafiramadhan.komikbrowser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterRuleEngineTest {
    @Test fun parsesHostsCommentsPlainDomainsAndAnchoredRules() {
        val engine = FilterRuleEngine.parse(
            listOf(
                """
                # komentar pagar
                ! komentar seru
                0.0.0.0 iklan.example
                127.0.0.1 tracker.example # komentar inline
                plain.example
                ||anchor.example^
                ||path.example/ads/banner.js
                """.trimIndent(),
            ),
        )
        assertTrue(engine.isBlocked("https://iklan.example/a.js"))
        assertTrue(engine.isBlocked("https://sub.tracker.example/x"))
        assertTrue(engine.isBlocked("https://plain.example/"))
        assertTrue(engine.isBlocked("https://cdn.anchor.example/x"))
        assertTrue(engine.isBlocked("https://path.example/ads/banner.js"))
        assertFalse(engine.isBlocked("https://path.example/other.js"))
        assertFalse(engine.isBlocked("https://notplain.example/"))
        assertFalse(engine.isBlocked("https://example.com/"))
    }

    @Test fun subdomainMatchesButLookalikeDoesNot() {
        val engine = FilterRuleEngine.fromText("||doubleclick.net^")
        assertTrue(engine.isBlocked("https://doubleclick.net/x"))
        assertTrue(engine.isBlocked("https://ads.doubleclick.net/x"))
        assertFalse(engine.isBlocked("https://notdoubleclick.net/x"))
        assertFalse(engine.isBlocked("https://doubleclick.net.evil.test/x"))
    }

    @Test fun thirdPartyOptionsRespectPageHost() {
        val engine = FilterRuleEngine.parse(
            listOf(
                "||ads.example.com^${'$'}third-party",
                "||first.example.com^${'$'}~third-party",
            ),
        )
        assertTrue(engine.isBlocked("https://ads.example.com/x", pageHost = "komik.test"))
        assertFalse(engine.isBlocked("https://ads.example.com/x", pageHost = "example.com"))
        assertTrue(engine.isBlocked("https://first.example.com/x", pageHost = "example.com"))
        assertFalse(engine.isBlocked("https://first.example.com/x", pageHost = "komik.test"))
    }

    @Test fun substringRulesRespectThirdPartyOptionAndMinimumSafeLength() {
        val engine = FilterRuleEngine.parse(
            listOf(
                "/promo-spesial.js\$third-party",
                "/ad/",
                "abc",
            ),
        )
        assertTrue(engine.isBlocked("https://cdn.example/promo-spesial.js", pageHost = "komik.test"))
        assertFalse(engine.isBlocked("https://cdn.example/promo-spesial.js", pageHost = "cdn.example"))
        // Aturan substring sangat pendek (di bawah batas aman) diabaikan.
        val shortEngine = FilterRuleEngine.parse(listOf("/ad/", "abc"))
        assertFalse(shortEngine.isBlocked("https://komik.test/load/page.js", pageHost = "komik.test"))
    }

    @Test fun exceptionsOverrideBlockedRules() {
        val engine = FilterRuleEngine.parse(
            listOf("||ads.example^", "||cdn.example^"),
            listOf("@@||ads.example^", "@@||cdn.example/ok.js"),
        )
        assertFalse(engine.isBlocked("https://ads.example/x"))
        assertTrue(engine.isBlocked("https://cdn.example/bad.js"))
        assertFalse(engine.isBlocked("https://cdn.example/ok.js"))
    }

    @Test fun cosmeticRulesRespectDomainAndExceptions() {
        val engine = FilterRuleEngine.fromText(
            "##.banner-ad",
            "komik.test##.popup",
            "komik.test#@#.banner-ad",
        )
        assertEquals(listOf(".popup"), engine.hiddenSelectors("komik.test"))
        assertEquals(listOf(".banner-ad"), engine.hiddenSelectors("other.test"))
        assertTrue(engine.cosmeticCss("komik.test").contains(".popup { display: none !important; }"))
        assertFalse(engine.cosmeticCss("komik.test").contains(".banner-ad"))
        assertTrue(engine.cosmeticCss("other.test").contains(".banner-ad"))
        assertFalse(engine.cosmeticCss("other.test").contains(".popup"))
        assertTrue(engine.cosmeticCss("m.komik.test").contains(".popup"))
    }

    @Test fun handlingTenThousandRulesStaysFast() {
        val text = (0 until 10_000).joinToString("\n") { "||ads$it.test^" }
        val engine = FilterRuleEngine.parse(listOf(text))
        val started = System.nanoTime()
        repeat(2_000) { index ->
            assertTrue(engine.isBlocked("https://ads${index % 10_000}.test/x"))
        }
        assertFalse(engine.isBlocked("https://komik.test/x"))
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("elapsed=$elapsedMs ms", elapsedMs < 2_000)
    }

    @Test fun handlesWindowsNewlinesAndWildcardPatterns() {
        val engine = FilterRuleEngine.fromText(
            "||iklan.test^\r\n##.iklan-atas\r\n",
            "||cdn.test/ads/*/promo.js",
        )
        assertTrue(engine.isBlocked("https://iklan.test/x"))
        assertTrue(engine.isBlocked("https://cdn.test/ads/123/promo.js"))
        assertFalse(engine.isBlocked("https://cdn.test/ads/123/isi.js"))
        assertEquals(listOf(".iklan-atas"), engine.hiddenSelectors("komik.test"))
    }
}
