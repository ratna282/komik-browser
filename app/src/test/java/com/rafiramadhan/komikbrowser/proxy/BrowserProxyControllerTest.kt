package com.rafiramadhan.komikbrowser.proxy

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI

class BrowserProxyControllerTest {
    private class FakeSink : ProxyOverrideSink {
        var cleared = 0
        val applied = mutableListOf<Triple<String, Int, List<String>>>()
        override fun apply(host: String, port: Int, bypass: List<String>) {
            applied += Triple(host, port, bypass)
        }
        override fun clear() {
            cleared++
        }
    }

    private val sink = FakeSink()
    private var now = 0L

    private fun controller(
        supported: Boolean = true,
        probe: (ProxyConfig, String, Int) -> Unit = { _, _, _ -> },
    ) = BrowserProxyController(
        sink = sink,
        supportsWebViewOverride = { supported },
        clockMs = { now },
        probe = probe,
    )

    @Test fun modeSelectionDirectForPlainHttpAndHttpsBridgeOtherwise() {
        val c = controller()
        assertEquals(ProxyMode.OFF, c.modeFor(ProxySettings(enabled = false, host = "h", port = 80)))
        assertEquals(
            ProxyMode.DIRECT,
            c.modeFor(ProxySettings(enabled = true, type = ProxyType.HTTP, host = "h", port = 8080)),
        )
        assertEquals(
            ProxyMode.DIRECT,
            c.modeFor(ProxySettings(enabled = true, type = ProxyType.HTTPS, host = "h", port = 8443)),
        )
        assertEquals(
            ProxyMode.BRIDGE,
            c.modeFor(ProxySettings(enabled = true, type = ProxyType.SOCKS5, host = "h", port = 1080)),
        )
        assertEquals(
            ProxyMode.BRIDGE,
            c.modeFor(ProxySettings(enabled = true, type = ProxyType.HTTP, host = "h", port = 8080, username = "u")),
        )
    }

    @Test fun validationRejectsMissingHostAndOutOfRangePort() {
        val c = controller()
        assertTrue(c.validate(ProxySettings(enabled = true, host = "", port = 8080))!!.contains("Host"))
        assertTrue(c.validate(ProxySettings(enabled = true, host = "h", port = 0))!!.contains("Port"))
        assertTrue(c.validate(ProxySettings(enabled = true, host = "h", port = 70000))!!.contains("Port"))
        assertNull(c.validate(ProxySettings(enabled = true, host = "h", port = 8080)))
        assertNull(c.validate(ProxySettings(enabled = false, host = "", port = 0)))
    }

    @Test fun bypassRulesAlwaysContainLocalHostsUpstreamAndCustomEntries() {
        val c = controller()
        val rules = c.bypassRules(
            ProxySettings(enabled = true, host = "Proxy.Example", port = 8080, bypassList = listOf("situs.test", "*.local")),
            extraHosts = listOf("api.ai.test", "dns.test"),
        )
        assertTrue(rules.contains("localhost"))
        assertTrue(rules.contains("127.0.0.1"))
        assertTrue(rules.contains("<local>"))
        assertTrue(rules.contains("proxy.example"))
        assertTrue(rules.contains("situs.test"))
        assertTrue(rules.contains("*.local"))
        assertTrue(rules.contains("api.ai.test"))
        assertTrue(rules.contains("dns.test"))
    }

    @Test fun okHttpProxyOffReturnsNullAndDirectReturnsHttpProxy() {
        val c = controller()
        assertNull(c.okHttpProxy(ProxySettings(enabled = false, host = "h", port = 80)))
        val direct = ProxySettings(enabled = true, type = ProxyType.HTTP, host = "10.0.0.5", port = 8080)
        val proxy = c.okHttpProxy(direct)
        assertNotNull(proxy)
        assertEquals(Proxy.Type.HTTP, proxy!!.type())
        assertEquals(InetSocketAddress("10.0.0.5", 8080), proxy.address())
    }

    @Test fun okHttpProxyHonoursBypassAiAndDohToggles() {
        val c = controller()
        val settings = ProxySettings(
            enabled = true,
            type = ProxyType.HTTP,
            host = "10.0.0.5",
            port = 8080,
            proxyAiRequests = false,
            proxyDohRequests = false,
        )
        assertNull(c.okHttpProxy(settings, URI("https://localhost/x"), aiHost = "api.ai.test", dohHost = "dns.test"))
        assertNull(c.okHttpProxy(settings, URI("https://127.0.0.1/x"), aiHost = "api.ai.test", dohHost = "dns.test"))
        assertNull(c.okHttpProxy(settings, URI("https://10.0.0.5/x"), aiHost = "api.ai.test", dohHost = "dns.test"))
        assertNull(c.okHttpProxy(settings, URI("https://api.ai.test/v1"), aiHost = "api.ai.test", dohHost = "dns.test"))
        assertNull(c.okHttpProxy(settings, URI("https://dns.test/q"), aiHost = "api.ai.test", dohHost = "dns.test"))
        assertNotNull(c.okHttpProxy(settings, URI("https://situs.test/"), aiHost = "api.ai.test", dohHost = "dns.test"))

        val aiOn = settings.copy(proxyAiRequests = true)
        assertNotNull(c.okHttpProxy(aiOn, URI("https://api.ai.test/v1"), aiHost = "api.ai.test", dohHost = "dns.test"))
        val dohOn = settings.copy(proxyDohRequests = true)
        assertNotNull(c.okHttpProxy(dohOn, URI("https://dns.test/q"), aiHost = "api.ai.test", dohHost = "dns.test"))
    }

    @Test fun okHttpProxyForBridgeModeUsesLoopbackBridge() {
        val c = controller()
        val settings = ProxySettings(enabled = true, type = ProxyType.SOCKS5, host = "10.0.0.5", port = 1080)
        val proxy = c.okHttpProxy(settings)
        assertNotNull(proxy)
        val address = proxy!!.address() as InetSocketAddress
        assertTrue(address.address.isLoopbackAddress)
        assertTrue(address.port > 0)
        c.close()
    }

    @Test fun testProxyReportsLatencyInMillisAndSeconds() = runTest {
        var clock = 0L
        val c = BrowserProxyController(
            sink = sink,
            supportsWebViewOverride = { true },
            clockMs = { clock },
            probe = { _, _, _ -> clock += 342 },
        )
        val settings = ProxySettings(enabled = true, type = ProxyType.HTTP, host = "10.0.0.5", port = 8080)
        val ok = c.testProxy(settings)
        assertTrue(ok.ok)
        assertEquals(342L, ok.latencyMs)
        assertEquals("Proxy terhubung (342 ms).", ok.message)

        clock = 0L
        val slow = BrowserProxyController(
            sink = sink,
            supportsWebViewOverride = { true },
            clockMs = { clock },
            probe = { _, _, _ -> clock += 1250 },
        )
        assertEquals("Proxy terhubung (1,25 dtk).", slow.testProxy(settings).message)
    }

    @Test fun testProxyFailureAndValidationMessages() = runTest {
        var clock = 0L
        val c = BrowserProxyController(
            sink = sink,
            supportsWebViewOverride = { true },
            clockMs = { clock },
            probe = { _, _, _ -> clock += 185; throw IllegalStateException("Auth proxy gagal") },
        )
        val fail = c.testProxy(ProxySettings(enabled = true, host = "10.0.0.5", port = 8080))
        assertFalse(fail.ok)
        assertEquals(185L, fail.latencyMs)
        assertEquals("Auth proxy gagal (185 ms)", fail.message)

        val invalid = c.testProxy(ProxySettings(enabled = true, host = "", port = 0))
        assertFalse(invalid.ok)
        assertTrue(invalid.message.contains("Host"))
    }

    @Test fun applyOffClearsWebViewOverrideAndOnAppliesDirect() {
        val c = controller()
        val off = c.apply(ProxySettings(enabled = false))
        assertEquals(ProxyMode.OFF, off.mode)
        assertEquals(1, sink.cleared)

        val on = c.apply(ProxySettings(enabled = true, type = ProxyType.HTTP, host = "10.0.0.5", port = 8080))
        assertTrue(on.ok)
        assertEquals(ProxyMode.DIRECT, on.mode)
        assertTrue(on.webViewSupported)
        assertNull(on.warning)
        assertEquals(1, sink.applied.size)
        val (host, port, bypass) = sink.applied[0]
        assertEquals("10.0.0.5", host)
        assertEquals(8080, port)
        assertTrue(bypass.contains("localhost"))
        assertTrue(bypass.contains("10.0.0.5"))
    }

    @Test fun applyBridgeUsesLoopbackAndWarnsWhenWebViewUnsupported() {
        val c = controller(supported = false)
        val result = c.apply(ProxySettings(enabled = true, type = ProxyType.SOCKS5, host = "10.0.0.5", port = 1080))
        assertTrue(result.ok)
        assertEquals(ProxyMode.BRIDGE, result.mode)
        assertFalse(result.webViewSupported)
        assertNotNull(result.warning)
        assertTrue(result.warning!!.contains("PROXY_OVERRIDE"))
        assertEquals("127.0.0.1", sink.applied.last().first)
        assertTrue(sink.applied.last().second > 0)
        c.close()
    }

    @Test fun applyInvalidSettingsFailsWithoutTouchingSink() {
        val c = controller()
        val result = c.apply(ProxySettings(enabled = true, host = "", port = 0))
        assertFalse(result.ok)
        assertTrue(result.error!!.contains("Host"))
        assertEquals(0, sink.cleared)
        assertTrue(sink.applied.isEmpty())
    }
}
