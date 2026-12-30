package com.rafiramadhan.komikbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabStateCodecTest {
    @Test fun encodeOmitsPrivateLocalAndUnsafeTabs() {
        val tabs = listOf(
            BrowserTab("1", "https://a.test", "A", scrollY = 300),
            BrowserTab("2", "https://rahasia.test", "R", isPrivate = true),
            BrowserTab("3", "txt://lokal", "L", content = "<pre>x</pre>"),
            BrowserTab("4", "javascript:alert(1)", "X"),
            BrowserTab("5", null, "Baru"),
            BrowserTab("6", "http://b.test", "B", scrollY = -5),
        )

        val encoded = TabStateCodec.encode(tabs)
        val decoded = TabStateCodec.decode(encoded)

        assertEquals(
            listOf(
                SavedTab("https://a.test", "A", 300),
                SavedTab("http://b.test", "B", 0),
            ),
            decoded,
        )
        assertFalse(encoded.contains("rahasia"))
        assertFalse(encoded.contains("txt://"))
    }

    @Test fun decodeCorruptReturnsEmpty() {
        assertTrue(TabStateCodec.decode("{rusak").isEmpty())
        assertTrue(TabStateCodec.decode(null).isEmpty())
        assertTrue(TabStateCodec.decode("""[{"url":"javascript:x"}]""").isEmpty())
    }

    @Test fun encodeUrlsMatchesLegacyFormat() {
        val tabs = listOf(
            BrowserTab("1", "https://a.test"),
            BrowserTab("2", "https://p.test", isPrivate = true),
            BrowserTab("3", null),
        )
        assertEquals("""["https://a.test"]""", TabStateCodec.encodeUrls(tabs))
        assertEquals(listOf("https://a.test"), TabStateCodec.decodeUrls("""["https://a.test"]"""))
    }
}
