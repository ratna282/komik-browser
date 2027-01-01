package com.rafiramadhan.komikbrowser.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionsTest {
    @Test fun newerVersionsAreDetected() {
        assertTrue(UpdateVersions.isNewer("0.2.0", "0.1.0"))
        assertTrue(UpdateVersions.isNewer("v0.2.0", "0.1.9"))
        assertTrue(UpdateVersions.isNewer("0.10.0", "0.9.9"))
        assertTrue(UpdateVersions.isNewer("1.0", "0.9.9"))
        assertTrue(UpdateVersions.isNewer("0.2.0-rc1", "0.1.0"))
    }

    @Test fun sameOrOlderVersionsAreNotNewer() {
        assertFalse(UpdateVersions.isNewer("0.1.0", "0.1.0"))
        assertFalse(UpdateVersions.isNewer("v0.1.0", "0.1.0"))
        assertFalse(UpdateVersions.isNewer("0.1", "0.1.0"))
        assertFalse(UpdateVersions.isNewer("0.0.9", "0.1.0"))
        assertFalse(UpdateVersions.isNewer("", "0.1.0"))
        assertFalse(UpdateVersions.isNewer("abc", "0.1.0"))
        assertFalse(UpdateVersions.isNewer("0.2.0", "abc"))
    }

    @Test fun normalizeStripsPrefixAndWhitespace() {
        assertEquals("0.2.0", UpdateVersions.normalize(" v0.2.0 "))
        assertEquals("1.2.3", UpdateVersions.normalize("1.2.3"))
    }

    @Test fun settingsSubtitleDescribesEveryPhase() {
        val release = UpdateRelease(
            versionName = "0.2.0",
            tagName = "v0.2.0",
            notes = "",
            htmlUrl = "",
            apkName = "a.apk",
            apkUrl = "https://example.test/a.apk",
            apkSizeBytes = 100,
            sha256Url = "https://example.test/a.apk.sha256",
        )
        assertEquals("Versi 0.1.0", updateSettingsSubtitle(UpdateState(), "0.1.0"))
        assertEquals("Versi 0.1.0 • Memeriksa pembaruan…", updateSettingsSubtitle(UpdateState(phase = UpdatePhase.CHECKING, currentVersionName = "0.1.0")))
        assertEquals("Versi 0.1.0 • Sudah terbaru", updateSettingsSubtitle(UpdateState(phase = UpdatePhase.UP_TO_DATE, currentVersionName = "0.1.0")))
        assertEquals(
            "Versi 0.1.0 • Versi 0.2.0 tersedia",
            updateSettingsSubtitle(UpdateState(phase = UpdatePhase.AVAILABLE, currentVersionName = "0.1.0", release = release)),
        )
        assertEquals(
            "Mengunduh 0.2.0 50%",
            updateSettingsSubtitle(
                UpdateState(
                    phase = UpdatePhase.DOWNLOADING,
                    currentVersionName = "0.1.0",
                    release = release,
                    downloadedBytes = 50,
                    totalBytes = 100,
                ),
            ),
        )
        assertEquals(
            "Versi 0.2.0 siap dipasang",
            updateSettingsSubtitle(UpdateState(phase = UpdatePhase.READY_TO_INSTALL, currentVersionName = "0.1.0", release = release)),
        )
        assertEquals(
            "Versi 0.1.0 • Koneksi gagal",
            updateSettingsSubtitle(UpdateState(phase = UpdatePhase.FAILED, currentVersionName = "0.1.0", message = "Koneksi gagal")),
        )
    }

    @Test fun progressIsOnlyComputedWhileDownloadingWithKnownTotal() {
        assertEquals(0.5f, UpdateState(phase = UpdatePhase.DOWNLOADING, downloadedBytes = 50, totalBytes = 100).progress)
        assertEquals(null, UpdateState(phase = UpdatePhase.DOWNLOADING, downloadedBytes = 50, totalBytes = 0).progress)
        assertEquals(null, UpdateState(phase = UpdatePhase.AVAILABLE, downloadedBytes = 50, totalBytes = 100).progress)
        assertEquals(1f, UpdateState(phase = UpdatePhase.DOWNLOADING, downloadedBytes = 200, totalBytes = 100).progress)
    }
}
