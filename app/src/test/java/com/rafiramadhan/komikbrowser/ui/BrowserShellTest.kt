package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BrowserShellTest {
    @get:Rule val compose = createComposeRule()

    private fun launchApp() {
        val vm = AppViewModel(InMemoryKeyValueStore())
        compose.setContent { KomikBrowserTheme { KomikBrowserApp(viewModel = vm) } }
    }

    @Test fun chromeShellHasSingleTopBarWithoutBottomNavigation() {
        launchApp()
        compose.onNodeWithTag("nav-home").assertExists()
        compose.onNodeWithTag("url-input").assertExists()
        compose.onNodeWithTag("tab-count-button").assertExists()
        compose.onNodeWithTag("menu-button").assertExists()
        // Bottom navigation ala lama sudah dihapus.
        listOf("nav-browser", "nav-downloads", "nav-history", "nav-settings").forEach { tag ->
            compose.onNodeWithTag(tag).assertDoesNotExist()
        }
    }

    @Test fun overflowMenuSettingsShowsSettingsScreen() {
        launchApp()
        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-settings").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Mesin pencari").assertExists()
    }
}
