package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.ui.onboarding.UblockDnsOnboardingScreen
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import com.rafiramadhan.komikbrowser.vpn.DohResult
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
class UblockDnsOnboardingTest {
    @get:Rule val compose = createComposeRule()

    private val validUrl = "https://abc.doh.ublockdns.com/dns-query?k=1"

    private fun setScreen(
        settings: BrowserSettings = BrowserSettings(),
        testDoh: suspend (String) -> DohResult = { DohResult.Error("tidak dipakai") },
        onSave: (String, Boolean) -> Unit = { _, _ -> },
        onOpenUrl: (String) -> Unit = {},
    ) {
        compose.setContent {
            KomikBrowserTheme {
                UblockDnsOnboardingScreen(
                    settings = settings,
                    onSave = onSave,
                    onOpenUrl = onOpenUrl,
                    onBack = {},
                    testDoh = testDoh,
                )
            }
        }
    }

    @Test fun showsStepTextsAndTestDisabledWhenEmpty() {
        setScreen()
        compose.onNodeWithText("Buat akun").assertExists()
        compose.onNodeWithText("Dashboard").assertExists()
        compose.onNodeWithText("DoH URL").assertExists()
        compose.onNodeWithTag("doh-test-button").assertIsNotEnabled()
    }

    @Test fun testButtonEnablesWhenValidUrlTyped() {
        setScreen()
        compose.onNodeWithTag("doh-url-input").performTextInput(validUrl)
        compose.waitForIdle()
        compose.onNodeWithTag("doh-test-button").assertIsEnabled()
    }

    @Test fun clickingTestWithOkResultShowsLatency() {
        var calledWith: String? = null
        setScreen(
            testDoh = { url ->
                calledWith = url
                DohResult.Ok(42)
            },
        )
        compose.onNodeWithTag("doh-url-input").performTextInput(validUrl)
        compose.waitForIdle()
        compose.onNodeWithTag("doh-test-button").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Terhubung (42 ms)").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Terhubung (42 ms)").assertExists()
        assertEquals(validUrl, calledWith)
    }

    @Test fun invalidUrlShowsValidationErrorAndDoesNotCallTest() {
        var called = false
        setScreen(testDoh = { called = true; DohResult.Ok(1) })
        compose.onNodeWithTag("doh-url-input").performTextInput("https://evil.com/dns-query")
        compose.waitForIdle()
        compose.onNodeWithTag("doh-test-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("DoH URL harus https dari ublockdns.com, Google, Cloudflare, atau Quad9.").assertExists()
        assertTrue(!called)
    }

    @Test fun enablingToggleWithValidUrlCallsOnSave() {
        val saved = mutableListOf<Pair<String, Boolean>>()
        setScreen(onSave = { url, enabled -> saved += url to enabled })
        compose.onNodeWithTag("doh-url-input").performTextInput(validUrl)
        compose.waitForIdle()
        compose.onNodeWithTag("doh-enable-toggle").performClick()
        compose.waitForIdle()
        assertEquals(listOf(validUrl to true), saved)
    }

    @Test fun enablingToggleWithInvalidUrlDoesNotEnable() {
        val saved = mutableListOf<Pair<String, Boolean>>()
        setScreen(onSave = { url, enabled -> saved += url to enabled })
        compose.onNodeWithTag("doh-url-input").performTextInput("http://abc.ublockdns.com/dns-query")
        compose.waitForIdle()
        compose.onNodeWithTag("doh-enable-toggle").performClick()
        compose.waitForIdle()
        assertTrue(saved.isEmpty())
        compose.onNodeWithText("DoH URL harus https dari ublockdns.com, Google, Cloudflare, atau Quad9.").assertExists()
    }
}
