package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BrowserShellTest {
    @get:Rule val compose = createComposeRule()

    private fun launchApp() {
        val vm = AppViewModel(InMemoryKeyValueStore())
        compose.setContent { KomikBrowserTheme { KomikBrowserApp(viewModel = vm) } }
    }

    @Test fun bottomNavShowsFourMenuItems() {
        launchApp()
        listOf(
            "nav-browser" to "Beranda",
            "nav-downloads" to "Unduhan",
            "nav-history" to "Riwayat",
            "nav-settings" to "Pengaturan",
        ).forEach { (tag, label) ->
            compose.onNodeWithTag(tag).assertTextEquals(label)
        }
    }

    @Test fun settingsNavShowsSettingsScreen() {
        launchApp()
        compose.onNodeWithTag("nav-settings").performClick()
        compose.onNodeWithText("Mesin pencari").assertExists()
    }
}
