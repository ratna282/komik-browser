package com.rafiramadhan.komikbrowser.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.rafiramadhan.komikbrowser.browser.Bookmark
import com.rafiramadhan.komikbrowser.browser.DownloadEntry
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.ui.browser.BookmarksScreen
import com.rafiramadhan.komikbrowser.ui.browser.BrowserSettingsScreen
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Task7UiTest {
    @get:Rule val compose = createComposeRule()

    private val dayMs = 24L * 60 * 60 * 1000

    @Test fun historyGroupsByDateAndFiltersWithSearch() {
        val now = 1_800_000_000_000L
        val entries = listOf(
            HistoryEntry("https://a.test/1", "Alpha", now - 60_000),
            HistoryEntry("https://b.test/2", "Beta", now - dayMs),
            HistoryEntry("https://c.test/3", "Gamma", now - 3 * dayMs),
        )
        compose.setContent {
            KomikBrowserTheme {
                HistoryScreen(
                    entries = entries,
                    onOpen = {},
                    onRemove = {},
                    onClear = {},
                    now = now,
                )
            }
        }
        compose.onNodeWithTag("history-group-Hari ini").assertExists()
        compose.onNodeWithTag("history-group-Kemarin").assertExists()
        compose.onNodeWithTag("history-group-Sebelumnya").assertExists()
        compose.onNodeWithText("Alpha").assertExists()
        compose.onNodeWithText("Beta").assertExists()
        compose.onNodeWithText("Gamma").assertExists()

        compose.onNodeWithTag("history-search").performTextInput("Beta")
        compose.waitForIdle()
        compose.onNodeWithTag("history-row-https://b.test/2").assertExists()
        compose.onNodeWithTag("history-row-https://a.test/1").assertDoesNotExist()
        compose.onNodeWithTag("history-row-https://c.test/3").assertDoesNotExist()
    }

    @Test fun historyClearRequiresConfirmation() {
        var cleared = false
        compose.setContent {
            KomikBrowserTheme {
                HistoryScreen(
                    entries = listOf(HistoryEntry("https://a.test", "Alpha", System.currentTimeMillis())),
                    onOpen = {},
                    onRemove = {},
                    onClear = { cleared = true },
                )
            }
        }
        compose.onNodeWithText("Bersihkan").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-dialog").assertExists()
        compose.onNodeWithText("Alpha").assertExists()
        compose.onNodeWithTag("confirm-cancel").performClick()
        compose.waitForIdle()
        assertTrue(!cleared)
        compose.onNodeWithTag("confirm-dialog").assertDoesNotExist()

        compose.onNodeWithText("Bersihkan").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-action").performClick()
        compose.waitForIdle()
        assertTrue(cleared)
    }

    @Test fun downloadsShowStatusBadgesAndFilterWithSearch() {
        val now = System.currentTimeMillis()
        compose.setContent {
            KomikBrowserTheme {
                DownloadsScreen(
                    downloads = listOf(
                        DownloadEntry("1", "https://x.test/a.jpg", "komik.jpg", "Diunduh", now),
                        DownloadEntry("2", "https://x.test/b.cbz", "bab1.cbz", "Gagal", now),
                        DownloadEntry("3", "https://x.test/c.pdf", "novel.pdf", "Berjalan", now),
                    ),
                    onRemove = {},
                    onClear = {},
                )
            }
        }
        compose.onNodeWithText("Selesai").assertExists()
        compose.onNodeWithText("Gagal").assertExists()
        compose.onNodeWithText("Berjalan").assertExists()

        compose.onNodeWithTag("downloads-search").performTextInput("novel")
        compose.waitForIdle()
        compose.onNodeWithText("novel.pdf").assertExists()
        compose.onNodeWithText("komik.jpg").assertDoesNotExist()
    }

    @Test fun bookmarksSearchAndEditDialog() {
        var editedTitle: String? = null
        compose.setContent {
            KomikBrowserTheme {
                BookmarksScreen(
                    bookmarks = listOf(
                        Bookmark("https://a.test/page", "Judul A", 1),
                        Bookmark("https://b.test/page", "Judul B", 2),
                    ),
                    onOpen = {},
                    onDelete = {},
                    onEdit = { _, title -> editedTitle = title },
                )
            }
        }
        compose.onNodeWithTag("bookmarks-search").performTextInput("Judul B")
        compose.waitForIdle()
        compose.onNodeWithTag("bookmark-row-https://b.test/page").assertExists()
        compose.onNodeWithTag("bookmark-row-https://a.test/page").assertDoesNotExist()

        compose.onNodeWithTag("bookmark-edit-https://b.test/page").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("bookmark-edit-title").performTextReplacement("Judul Baru")
        compose.onNodeWithTag("bookmark-edit-save").performClick()
        compose.waitForIdle()
        assertEquals("Judul Baru", editedTitle)
    }

    @Test fun settingsScreenShowsGroupedSectionsAndStatusSubtitles() {
        compose.setContent {
            KomikBrowserTheme {
                SettingsScreen(
                    settings = BrowserSettings(dohUrl = "https://cloudflare-dns.com/dns-query", adblockEnabled = true),
                    onSearchEngineChange = {},
                    adblockEnabled = true,
                    dnsEnabled = true,
                )
            }
        }
        compose.onNodeWithText("Penerjemahan").assertExists()
        compose.onNodeWithText("Privasi & Koneksi").assertExists()
        compose.onNodeWithText("Browser & Tampilan").performScrollTo().assertExists()
        compose.onNodeWithText("Aktif • cloudflare-dns.com").assertExists()
        compose.onNodeWithText("Normal").assertExists()
        compose.onNodeWithText("Ikuti Sistem").assertExists()
    }

    @Test fun browserSettingsExposesThemeAndBrowsingControls() {
        var selectedTheme = ""
        compose.setContent {
            KomikBrowserTheme {
                BrowserSettingsScreen(
                    settings = BrowserSettings(),
                    onDesktopModeChange = {},
                    onAutoHideChange = {},
                    onSearchEngineChange = {},
                    onThemeModeChange = { selectedTheme = it.id },
                )
            }
        }
        compose.onNodeWithText("Tampilan & Tema").assertExists()
        compose.onNodeWithTag("browser-setting-theme-amoled").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("amoled", selectedTheme)
        compose.onNodeWithTag("browser-setting-desktop").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("browser-setting-engine-bing").performScrollTo().assertExists()
    }
}
