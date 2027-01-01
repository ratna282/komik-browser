package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import com.rafiramadhan.komikbrowser.update.UpdatePhase
import com.rafiramadhan.komikbrowser.update.UpdateRelease
import com.rafiramadhan.komikbrowser.update.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpdateDialogTest {
    @get:Rule val compose = createComposeRule()

    private val release = UpdateRelease(
        versionName = "0.3.0",
        tagName = "v0.3.0",
        notes = "Fitur baru\nPerbaikan bug",
        htmlUrl = "https://github.com/ratna282/komik-browser/releases/tag/v0.3.0",
        apkName = "komik-browser-0.3.0.apk",
        apkUrl = "https://example.test/komik-browser-0.3.0.apk",
        apkSizeBytes = 1024L * 1024L,
        sha256Url = "https://example.test/komik-browser-0.3.0.apk.sha256",
    )

    private fun state(phase: UpdatePhase, dialogVisible: Boolean = true, message: String? = null) = UpdateState(
        phase = phase,
        currentVersionName = "0.2.0",
        release = release,
        dialogVisible = dialogVisible,
        message = message,
    )

    @Test fun availableDialogShowsVersionsNotesAndButtons() {
        var confirmed = 0
        var dismissed = 0
        compose.setContent {
            KomikBrowserTheme {
                UpdateDialog(
                    state = state(UpdatePhase.AVAILABLE),
                    onConfirm = { confirmed++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        compose.onNodeWithTag("update-dialog").assertExists()
        compose.onNodeWithText("Pembaruan tersedia").assertIsDisplayed()
        compose.onNodeWithText("Versi 0.2.0 → 0.3.0").assertExists()
        compose.onNodeWithTag("update-dialog-notes").assertExists()
        compose.onNodeWithText("Catatan rilis").assertExists()
        compose.onNodeWithTag("update-confirm").performClick()
        compose.onNodeWithTag("update-dismiss").performClick()
        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    @Test fun downloadingDialogShowsProgressAndCancel() {
        var cancelled = 0
        compose.setContent {
            KomikBrowserTheme {
                UpdateDialog(
                    state = state(UpdatePhase.DOWNLOADING).copy(downloadedBytes = 512L * 1024L, totalBytes = 1024L * 1024L),
                    onConfirm = {},
                    onDismiss = {},
                    onCancelDownload = { cancelled++ },
                )
            }
        }
        compose.onNodeWithText("Mengunduh pembaruan").assertIsDisplayed()
        compose.onNodeWithTag("update-dialog-progress").assertExists()
        compose.onNodeWithText("50% (512 KB / 1.0 MB)").assertExists()
        compose.onNodeWithText("Batalkan").performClick()
        assertEquals(1, cancelled)
    }

    @Test fun downloadingDialogWithoutKnownTotalShowsIndeterminateText() {
        compose.setContent {
            KomikBrowserTheme {
                UpdateDialog(
                    state = state(UpdatePhase.DOWNLOADING).copy(downloadedBytes = 0L, totalBytes = 0L),
                    onConfirm = {},
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithTag("update-dialog-progress").assertExists()
        compose.onNodeWithText("Mengunduh…").assertExists()
    }

    @Test fun readyDialogOffersInstallButton() {
        var confirmed = 0
        compose.setContent {
            KomikBrowserTheme {
                UpdateDialog(
                    state = state(UpdatePhase.READY_TO_INSTALL),
                    onConfirm = { confirmed++ },
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Siap dipasang").assertIsDisplayed()
        compose.onNodeWithText("Install").performClick()
        assertEquals(1, confirmed)
    }

    @Test fun failedDialogShowsErrorAndRetry() {
        var confirmed = 0
        var dismissed = 0
        compose.setContent {
            KomikBrowserTheme {
                UpdateDialog(
                    state = state(UpdatePhase.FAILED, message = "Koneksi terputus."),
                    onConfirm = { confirmed++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        compose.onNodeWithText("Pembaruan gagal").assertIsDisplayed()
        compose.onNodeWithTag("update-dialog-error").assertExists()
        compose.onNodeWithText("Koneksi terputus.").assertExists()
        compose.onNodeWithText("Coba lagi").performClick()
        compose.onNodeWithText("Tutup").performClick()
        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    @Test fun settingsScreenShowsUpdateRowAndTriggersCheck() {
        var checks = 0
        compose.setContent {
            KomikBrowserTheme {
                SettingsScreen(
                    settings = BrowserSettings(),
                    onSearchEngineChange = {},
                    updateSubtitle = "Versi 0.2.0 • Sudah terbaru",
                    onCheckUpdate = { checks++ },
                )
            }
        }
        compose.onNodeWithTag("settings-update").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Periksa Pembaruan").assertExists()
        compose.onNodeWithText("Versi 0.2.0 • Sudah terbaru").assertExists()
        compose.onNodeWithTag("settings-update").performClick()
        assertEquals(1, checks)
    }
}
