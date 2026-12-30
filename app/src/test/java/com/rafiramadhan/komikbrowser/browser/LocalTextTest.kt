package com.rafiramadhan.komikbrowser.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalTextTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun readsFileUriWithUtf8AndBom() {
        val file = File.createTempFile("komik", ".txt")
        try {
            file.writeText("\uFEFFBaris satu\r\nBaris dua")
            val result = TxtFileReader.read(context, file.toURI().toString())
            assertEquals("Baris satu\nBaris dua", result.text)
            assertEquals(file.name, result.title)
        } finally {
            file.delete()
        }
    }

    @Test fun rejectsTooLargeFileAndUnsupportedUri() {
        val file = File.createTempFile("komik-besar", ".txt")
        try {
            file.writeText("x".repeat(TxtFileReader.MAX_BYTES + 1))
            val error = runCatching { TxtFileReader.read(context, file.toURI().toString()) }.exceptionOrNull()
            assertEquals(TxtFileReader.TOO_LARGE, error?.message)
        } finally {
            file.delete()
        }
        val unsupported = runCatching { TxtFileReader.read(context, "ftp://contoh.test/a.txt") }.exceptionOrNull()
        assertEquals(TxtFileReader.UNSUPPORTED, unsupported?.message)
    }

    @Test fun readerHtmlEscapesContentAndWrapsPre() {
        val html = LocalTextHtml.readerHtml("<b>Halo</b> & \"dunia\"")
        assertTrue(html.contains("<pre id=\"kb-plain-text\">"))
        assertTrue(html.contains("&lt;b&gt;Halo&lt;/b&gt; &amp; &quot;dunia&quot;"))
        assertFalse(html.contains("<b>Halo</b>"))
    }

    @Test fun localTabUrlUsesTxtScheme() {
        assertEquals("txt://lokal/abc", LocalTextHtml.localTabUrl("abc"))
    }
}
