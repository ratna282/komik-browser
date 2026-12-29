package com.rafiramadhan.komikbrowser.browser

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadStoreTest {
    private var now = 1_000L
    private var seq = 0
    private val kv = InMemoryKeyValueStore()
    private fun newStore() = DownloadStore(kv, { now }) { "d${++seq}" }

    @Test fun privateAddReturnsNullAndStoresNothing() {
        val result = newStore().add("https://x.test/a.cbz", "a.cbz", "Diunduh", isPrivate = true)

        assertNull(result)
        assertTrue(newStore().all().isEmpty())
        assertNull(kv.getString("downloads_v1"))
    }

    @Test fun normalAddStoresEntryAndPersists() {
        now = 5_000L

        val entry = newStore().add("https://x.test/komik.cbz", "komik.cbz", "Diunduh", isPrivate = false)

        assertEquals(DownloadEntry("d1", "https://x.test/komik.cbz", "komik.cbz", "Diunduh", 5_000L), entry)
        assertEquals(listOf(entry), newStore().all())
        assertTrue(kv.getString("downloads_v1")!!.trim().startsWith("["))
    }

    @Test fun newestFirstRemoveAndClear() {
        val store = newStore()
        now = 1_000L
        val first = store.add("https://a.test/1.cbz", "1.cbz", "Diunduh", isPrivate = false)!!
        now = 2_000L
        val second = store.add("https://b.test/2.cbz", "2.cbz", "Diunduh", isPrivate = false)!!

        assertEquals(listOf(second, first), store.all())

        store.remove(first.id)
        assertEquals(listOf(second), store.all())

        store.remove("tidak-ada")
        assertEquals(listOf(second), store.all())

        store.clear()
        assertTrue(store.all().isEmpty())
        assertTrue(newStore().all().isEmpty())
    }

    @Test fun corruptJsonReadsAsEmptyAndCanRecover() {
        kv.putString("downloads_v1", "{rusak")
        val store = newStore()
        assertTrue(store.all().isEmpty())

        now = 8_000L
        val entry = store.add("https://x.test/a.cbz", "a.cbz", "Diunduh", isPrivate = false)
        assertEquals(listOf(entry), store.all())
    }

    @Test fun fileNameFromUrlPath() {
        assertEquals(
            "komik.jpg",
            DownloadFileName.from("https://x.test/files/komik.jpg?x=1", null, null),
        )
    }

    @Test fun fileNameFromContentDisposition() {
        assertEquals(
            "bab1.cbz",
            DownloadFileName.from(
                "https://x.test/unduh?id=1",
                "attachment; filename=\"bab1.cbz\"",
                "application/octet-stream",
            ),
        )
        assertEquals(
            "bab1.cbz",
            DownloadFileName.from("https://x.test/unduh?id=1", "attachment; FILENAME=bab1.cbz", null),
        )
        assertEquals(
            "bab 1.cbz",
            DownloadFileName.from("https://x.test/unduh?id=1", "attachment; filename=\"bab 1.cbz\"", null),
        )
    }

    @Test fun contentDispositionWinsOverUrlName() {
        assertEquals(
            "bab1.cbz",
            DownloadFileName.from(
                "https://x.test/files/komik.jpg",
                "attachment; filename=\"bab1.cbz\"",
                "image/jpeg",
            ),
        )
    }

    @Test fun rfc5987FileNameStarIsDecoded() {
        assertEquals(
            "bab 1 komik.cbz",
            DownloadFileName.from(
                "https://x.test/unduh",
                "attachment; filename=\"fallback.cbz\"; filename*=UTF-8''bab%201%20komik.cbz",
                null,
            ),
        )
        assertEquals(
            "été.cbz",
            DownloadFileName.from(
                "https://x.test/unduh",
                "attachment; filename*=ISO-8859-1''%E9t%E9.cbz",
                null,
            ),
        )
    }

    @Test fun stripsPathsFromContentDispositionFileName() {
        assertEquals(
            "evil.cbz",
            DownloadFileName.from(
                "https://x.test/unduh",
                "attachment; filename=\"../../evil.cbz\"",
                null,
            ),
        )
        assertEquals(
            "evil.cbz",
            DownloadFileName.from(
                "https://x.test/unduh",
                "attachment; filename=\"..\\..\\evil.cbz\"",
                null,
            ),
        )
        assertEquals(
            "evil.cbz",
            DownloadFileName.from(
                "https://x.test/unduh",
                "attachment; filename=\"C:\\Users\\x\\evil.cbz\"",
                null,
            ),
        )
    }

    @Test fun sanitizesForbiddenCharactersAndLeadingDots() {
        assertEquals(
            "a_b_c_.cbz",
            DownloadFileName.from("https://x.test/unduh", "attachment; filename=\"a:b*c?.cbz\"", null),
        )
        assertEquals(
            "a_b.cbz",
            DownloadFileName.from("https://x.test/unduh", "attachment; filename=\"a\\\"b.cbz\"", null),
        )
        assertEquals(
            "hidden",
            DownloadFileName.from("https://x.test/unduh", "attachment; filename=\".hidden\"", null),
        )
    }

    @Test fun emptyOrUselessContentDispositionFallsBackToUrl() {
        assertEquals(
            "komik.jpg",
            DownloadFileName.from(
                "https://x.test/files/komik.jpg?x=1",
                "attachment; filename=\"\"",
                "image/jpeg",
            ),
        )
        assertEquals(
            "komik.jpg",
            DownloadFileName.from("https://x.test/files/komik.jpg", "attachment; filename=\"../\"", null),
        )
    }

    @Test fun decodesUrlEncodedBaseNameAndIgnoresQueryAndFragment() {
        assertEquals(
            "komik indo.jpg",
            DownloadFileName.from("https://x.test/files/komik%20indo.jpg?x=1#bagian", null, null),
        )
    }

    @Test fun fallsBackToMimeExtensionThenUnduhan() {
        assertEquals("unduhan.pdf", DownloadFileName.from("https://x.test/", null, "application/pdf"))
        assertEquals("unduhan.txt", DownloadFileName.from("https://x.test", null, "text/plain; charset=utf-8"))
        assertEquals("unduhan", DownloadFileName.from("https://x.test/", null, "application/x-tidak-dikenal"))
        assertEquals("unduhan", DownloadFileName.from("https://x.test", null, null))
        assertEquals("unduhan", DownloadFileName.from("", null, null))
    }

    @Test fun longFileNameKeepsExtension() {
        val longName = "a".repeat(300) + ".cbz"
        val result = DownloadFileName.from(
            "https://x.test/unduh",
            "attachment; filename=\"$longName\"",
            null,
        )
        assertTrue(result.length <= 120)
        assertTrue(result.endsWith(".cbz"))
    }
}
