package com.rafiramadhan.komikbrowser.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.rafiramadhan.komikbrowser.ui.components.AppEmptyState
import com.rafiramadhan.komikbrowser.ui.components.ConfirmActionDialog
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram
import com.rafiramadhan.komikbrowser.ui.components.SettingsSection
import com.rafiramadhan.komikbrowser.ui.components.StatusBadge
import com.rafiramadhan.komikbrowser.ui.components.StatusTone
import com.rafiramadhan.komikbrowser.ui.components.domainOf
import com.rafiramadhan.komikbrowser.ui.components.monogramLabel
import com.rafiramadhan.komikbrowser.ui.theme.DarkSemanticColors
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import com.rafiramadhan.komikbrowser.ui.theme.LightSemanticColors
import com.rafiramadhan.komikbrowser.ui.theme.ThemeMode
import com.rafiramadhan.komikbrowser.ui.theme.resolveDarkTheme
import com.rafiramadhan.komikbrowser.ui.theme.semantic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class DesignSystemTest {
    @get:Rule val compose = createComposeRule()

    @Test fun themeModeResolvesDarkAndSemanticColors() {
        assertFalse(resolveDarkTheme(ThemeMode.SYSTEM, systemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.SYSTEM, systemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, systemDark = true))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, systemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.AMOLED, systemDark = false))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromId(null))
        assertEquals(ThemeMode.AMOLED, ThemeMode.fromId("amoled"))
    }

    @Test fun themeProvidesSemanticTokensPerMode() {
        var observed = LightSemanticColors
        compose.setContent {
            KomikBrowserTheme(themeMode = ThemeMode.SYSTEM, darkTheme = true) {
                observed = MaterialTheme.semantic
            }
        }
        compose.waitForIdle()
        assertEquals(DarkSemanticColors, observed)
    }

    @Test fun amoledUsesPureBlackBackground() {
        var background = androidx.compose.ui.graphics.Color.Unspecified
        compose.setContent {
            KomikBrowserTheme(themeMode = ThemeMode.AMOLED, darkTheme = false) {
                background = MaterialTheme.colorScheme.background
            }
        }
        compose.waitForIdle()
        assertEquals(androidx.compose.ui.graphics.Color(0xFF000000), background)
    }

    @Test fun sharedComponentsRenderAndInvokeActions() {
        var confirmed = 0
        var emptyAction = 0
        compose.setContent {
            KomikBrowserTheme {
                SettingsSection(title = "Grup") {
                    AppEmptyState(
                        icon = Icons.Default.History,
                        title = "Kosong",
                        subtitle = "Belum ada data",
                        actionLabel = "Muat",
                        onAction = { emptyAction++ },
                    )
                    StatusBadge("Aktif", StatusTone.Success)
                    DomainMonogram("https://www.google.com/search")
                }
                ConfirmActionDialog(
                    title = "Hapus?",
                    message = "Data dihapus",
                    confirmLabel = "Hapus",
                    destructive = true,
                    onConfirm = { confirmed++ },
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Grup").assertExists()
        compose.onNodeWithText("Kosong").assertExists()
        compose.onNodeWithText("Aktif").assertExists()
        compose.onNodeWithTag("domain-monogram").assertExists()
        compose.onNodeWithTag("confirm-dialog").assertExists()
        compose.onNodeWithTag("confirm-action").performClick()
        assertEquals(1, confirmed)
        compose.onNodeWithText("Kosong").assertExists()
        compose.onNodeWithTag("empty-state").assertExists()
        assertEquals("google.com", domainOf("https://www.google.com/search"))
        assertEquals("G", monogramLabel("https://google.com"))
        assertEquals("T", monogramLabel("Tidak ada URL"))
    }
}
