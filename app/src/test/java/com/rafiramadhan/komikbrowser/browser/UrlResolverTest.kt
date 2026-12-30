package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.search.SearchEngines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlResolverTest {
    private val ddg = SearchEngines.byId("duckduckgo")

    @Test fun resolvesInputs() {
        assertEquals("https://example.com/a", UrlResolver.resolve("example.com/a", ddg))
        assertEquals("http://example.com", UrlResolver.resolve("http://example.com", ddg))
        assertEquals("https://duckduckgo.com/?q=komik+indo", UrlResolver.resolve("komik indo", ddg))
        assertEquals(
            "https://www.bing.com/search?q=komik+indo",
            UrlResolver.resolve("  komik indo ", SearchEngines.byId("bing")),
        )
        assertNull(UrlResolver.resolve("   ", ddg))
    }

    @Test fun trimsHttpsUrlAndKeepsScheme() {
        assertEquals("https://example.com/x?y=1", UrlResolver.resolve("  https://example.com/x?y=1  ", ddg))
    }

    @Test fun addsSchemeToHostWithPortAndPath() {
        assertEquals("https://example.com:8080/a/b", UrlResolver.resolve("example.com:8080/a/b", ddg))
        assertEquals("https://192.168.1.1", UrlResolver.resolve("192.168.1.1", ddg))
    }

    @Test fun encodesSearchQuery() {
        assertEquals("https://duckduckgo.com/?q=komik+indo", UrlResolver.resolve("  komik indo ", ddg))
        assertEquals("https://duckduckgo.com/?q=a%26b%3Dc", UrlResolver.resolve("a&b=c", ddg))
    }

    @Test fun whitespaceInsideHttpUrlBecomesSearch() {
        assertEquals(
            "https://duckduckgo.com/?q=http%3A%2F%2Fexample.com%2Fa+b",
            UrlResolver.resolve("http://example.com/a b", ddg),
        )
    }

    @Test fun dangerousSchemesNeverResolveToThemselves() {
        listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "intent://scan/#Intent;scheme=zxing;end",
            "data:text/html,<h1>x</h1>",
            "ftp://example.com/file",
        ).forEach { input ->
            val resolved = UrlResolver.resolve(input, ddg)!!
            assertTrue(resolved, resolved.startsWith("https://duckduckgo.com/?q="))
        }
    }

    @Test fun resolvesLocalhostWithHttp() {
        assertEquals("http://localhost", UrlResolver.resolve("localhost", ddg))
        assertEquals("http://localhost:8080/panel", UrlResolver.resolve("localhost:8080/panel", ddg))
        assertEquals("http://127.0.0.1:3000", UrlResolver.resolve("127.0.0.1:3000", ddg))
    }

    @Test fun queryWithSpacesStaysSearch() {
        assertEquals("https://duckduckgo.com/?q=one+piece", UrlResolver.resolve("one piece", ddg))
        assertEquals("https://duckduckgo.com/?q=komik+indo+terbaru", UrlResolver.resolve("komik indo terbaru", ddg))
    }

    @Test fun schemeMustBelongToHttpFamily() {
        assertEquals(
            "https://duckduckgo.com/?q=javascript%3Aalert%281%29",
            UrlResolver.resolve("javascript:alert(1)", ddg),
        )
    }
}
