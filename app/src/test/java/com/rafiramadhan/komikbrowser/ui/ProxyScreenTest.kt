package com.rafiramadhan.komikbrowser.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import com.rafiramadhan.komikbrowser.proxy.ProxyTester
import com.rafiramadhan.komikbrowser.proxy.ProxyType
import com.rafiramadhan.komikbrowser.ui.proxy.ProxyScreen
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme
import org.json.JSONObject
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
class ProxyScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun setScreen(
        proxies: List<ProxyConfig> = emptyList(),
        activeProxyId: String? = null,
        proxyEnabled: Boolean = false,
        onSetActive: (String?) -> Unit = {},
        onToggleEnabled: (Boolean) -> Unit = {},
        onSave: (ProxyConfig) -> Unit = {},
        onDelete: (String) -> Unit = {},
        onSyncVpn: () -> Unit = {},
        tester: ProxyTester = ProxyTester { """{"ok":true}""" },
    ) {
        compose.setContent {
            KomikBrowserTheme {
                ProxyScreen(
                    proxies = proxies,
                    activeProxyId = activeProxyId,
                    proxyEnabled = proxyEnabled,
                    onSetActive = onSetActive,
                    onToggleEnabled = onToggleEnabled,
                    onSave = onSave,
                    onDelete = onDelete,
                    onBack = {},
                    onSyncVpn = onSyncVpn,
                    tester = tester,
                )
            }
        }
    }

    private fun openAddDialogAndFill(
        name: String = "Rumah",
        host: String = "127.0.0.1",
        port: String = "1080",
    ) {
        compose.onNodeWithTag("proxy-add-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("proxy-name").performTextInput(name)
        compose.onNodeWithText("SOCKS5").performClick()
        compose.onNodeWithTag("proxy-host").performTextInput(host)
        compose.onNodeWithTag("proxy-port").performTextInput(port)
        compose.waitForIdle()
    }

    @Test fun emptyListShowsPlaceholder() {
        setScreen()
        compose.onNodeWithText("Belum ada proxy.").assertIsDisplayed()
    }

    @Test fun addButtonOpensDialogAndSavingSocks5ProxyEmitsConfig() {
        val saved = mutableListOf<ProxyConfig>()
        setScreen(onSave = { saved += it })
        openAddDialogAndFill()
        compose.onNodeWithTag("proxy-save-button").performClick()
        compose.waitForIdle()

        assertEquals(1, saved.size)
        val config = saved.single()
        assertTrue(config.id.isNotBlank())
        assertEquals("Rumah", config.name)
        assertEquals(ProxyType.SOCKS5, config.type)
        assertEquals("127.0.0.1", config.host)
        assertEquals(1080, config.port)
    }

    @Test fun outOfRangePortShowsErrorAndDoesNotSave() {
        val saved = mutableListOf<ProxyConfig>()
        setScreen(onSave = { saved += it })
        openAddDialogAndFill(port = "70000")
        compose.onNodeWithTag("proxy-save-button").performClick()
        compose.waitForIdle()

        assertTrue(saved.isEmpty())
        compose.onNodeWithText("Port harus 1-65535.").assertExists()
    }

    @Test fun toggleCallsOnToggleEnabledTrue() {
        val toggles = mutableListOf<Boolean>()
        setScreen(onToggleEnabled = { toggles += it })
        compose.onNodeWithTag("proxy-enabled-toggle").performClick()
        compose.waitForIdle()
        assertEquals(listOf(true), toggles)
    }

    @Test fun dialogTestButtonShowsConnectedMessage() {
        var called = false
        setScreen(
            tester = ProxyTester {
                called = true
                """{"ok":true}"""
            },
        )
        openAddDialogAndFill()
        compose.onNodeWithTag("proxy-test-button").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Proxy terhubung.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Proxy terhubung.").assertExists()
        assertTrue(called)
    }

    @Test fun dialogTestButtonShowsErrorMessage() {
        var testedJson: String? = null
        setScreen(
            tester = ProxyTester { raw ->
                testedJson = raw
                """{"ok":false,"error":"Autentikasi proxy gagal"}"""
            },
        )
        openAddDialogAndFill()
        compose.onNodeWithTag("proxy-test-button").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Autentikasi proxy gagal").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Autentikasi proxy gagal").assertExists()
        val json = JSONObject(testedJson!!)
        assertEquals("socks5", json.getString("type"))
        assertEquals("127.0.0.1", json.getString("host"))
        assertEquals(1080, json.getInt("port"))
    }
}
