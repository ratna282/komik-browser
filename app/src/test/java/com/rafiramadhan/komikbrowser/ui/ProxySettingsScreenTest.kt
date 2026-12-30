package com.rafiramadhan.komikbrowser.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.rafiramadhan.komikbrowser.proxy.ProxySettings
import com.rafiramadhan.komikbrowser.proxy.ProxyTestResult
import com.rafiramadhan.komikbrowser.proxy.ProxyType
import com.rafiramadhan.komikbrowser.ui.proxy.ProxySettingsScreen
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import kotlinx.coroutines.runBlocking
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
class ProxySettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private var saved: ProxySettings? = null
    private var testResult = ProxyTestResult(ok = true, latencyMs = 342, message = "Proxy terhubung (342 ms).")

    private fun launch(initial: ProxySettings = ProxySettings(), webViewSupported: Boolean = true) {
        saved = null
        compose.setContent {
            KomikBrowserTheme {
                ProxySettingsScreen(
                    settings = initial,
                    webViewSupported = webViewSupported,
                    onSave = { saved = it },
                    onTest = { testResult },
                    onBack = {},
                )
            }
        }
    }

    @Test fun saveAndUsePersistsEditedFields() {
        launch()
        compose.onNodeWithTag("proxy-enabled").performScrollTo().performClick()
        compose.onNodeWithTag("proxy-type-socks5").performScrollTo().performClick()
        compose.onNodeWithTag("proxy-host").performScrollTo().performTextReplacement("10.0.0.2")
        compose.onNodeWithTag("proxy-port").performScrollTo().performTextReplacement("1080")
        compose.onNodeWithTag("proxy-username").performScrollTo().performTextReplacement("u")
        compose.onNodeWithTag("proxy-password").performScrollTo().performTextReplacement("p")
        compose.onNodeWithTag("proxy-bypass").performScrollTo().performTextReplacement("situs.test, *.local")
        compose.onNodeWithTag("proxy-ai-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("proxy-doh-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("proxy-save-use").performScrollTo().performClick()
        compose.waitForIdle()

        val result = saved!!
        assertTrue(result.enabled)
        assertEquals(ProxyType.SOCKS5, result.type)
        assertEquals("10.0.0.2", result.host)
        assertEquals(1080, result.port)
        assertEquals("u", result.username)
        assertEquals("p", result.password)
        assertEquals(listOf("situs.test", "*.local"), result.bypassList)
        assertTrue(result.proxyAiRequests)
        assertTrue(result.proxyDohRequests)
    }

    @Test fun saveKeepsSwitchStateOffButStoresValues() {
        launch()
        compose.onNodeWithTag("proxy-host").performScrollTo().performTextReplacement("proxy.test")
        compose.onNodeWithTag("proxy-port").performScrollTo().performTextReplacement("8080")
        compose.onNodeWithTag("proxy-save").performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(saved!!.enabled)
        assertEquals("proxy.test", saved!!.host)
        assertEquals(8080, saved!!.port)
    }

    @Test fun testProxyShowsLatencyMessage() {
        launch()
        compose.onNodeWithTag("proxy-test").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("proxy-message").assertExists()
        compose.onNodeWithText("Proxy terhubung (342 ms).").assertExists()
    }

    @Test fun unsupportedWebViewShowsWarningAndSupportedHidesIt() {
        launch(webViewSupported = false)
        compose.onNodeWithTag("proxy-webview-warning").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PROXY_OVERRIDE", substring = true).assertExists()
    }

    @Test fun supportedWebViewHasNoWarningAndNoVpnText() {
        launch(webViewSupported = true)
        compose.onNodeWithTag("proxy-webview-warning").assertDoesNotExist()
        compose.onNodeWithText("VPN", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Izin VPN", substring = true).assertDoesNotExist()
    }

    @Test fun preloadedSettingsAreEditable() {
        launch(initial = ProxySettings(enabled = true, type = ProxyType.HTTPS, host = "h.test", port = 443))
        compose.onNodeWithTag("proxy-host").performScrollTo().performTextReplacement("baru.test")
        compose.onNodeWithTag("proxy-save").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(saved!!.enabled)
        assertEquals(ProxyType.HTTPS, saved!!.type)
        assertEquals("baru.test", saved!!.host)
    }
}
