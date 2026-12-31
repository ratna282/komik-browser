package com.rafiramadhan.komikbrowser.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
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
class AccessibilityAuditTest {
    @get:Rule val compose = createComposeRule()

    private fun assert48(tags: List<String>) {
        val min = with(compose.density) { 48.dp.toPx() }
        tags.forEach { tag ->
            val size = compose.onNodeWithTag(tag).fetchSemanticsNode().size
            assertTrue("$tag height ${size.height} < $min", size.height >= min - 0.5f)
            assertTrue("$tag width ${size.width} < $min", size.width >= min - 0.5f)
        }
    }

    @Test fun primaryTouchTargetsMeet48dp() {
        val vm = AppViewModel(InMemoryKeyValueStore())
        compose.setContent { KomikBrowserTheme { KomikBrowserApp(viewModel = vm) } }
        compose.waitForIdle()
        assert48(listOf("nav-home", "url-input", "tab-count-button", "menu-button"))

        compose.onNodeWithTag("menu-button").performClick()
        compose.waitForIdle()
        assert48(listOf("nav-back", "nav-forward", "bookmark-button", "nav-reload-stop"))
        compose.onNodeWithTag("nav-back").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("tab-count-button").performClick()
        compose.waitForIdle()
        val id = vm.browserController.tabs.value.activeTabId!!
        assert48(listOf("tab-menu", "tab-new", "tab-close-$id", "tab-duplicate-$id"))
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun narrowScreenWithLargeFontStillRendersHomeAndSettings() {
        val vm = AppViewModel(InMemoryKeyValueStore())
        compose.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(current.density, fontScale = 1.5f),
            ) {
                KomikBrowserTheme { KomikBrowserApp(viewModel = vm) }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertExists()
        compose.onNodeWithTag("menu-button").performClick()
        compose.onNodeWithTag("menu-settings").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Penerjemahan").assertExists()
        compose.onNodeWithText("Mesin pencari").performScrollTo().assertExists()
    }
}
