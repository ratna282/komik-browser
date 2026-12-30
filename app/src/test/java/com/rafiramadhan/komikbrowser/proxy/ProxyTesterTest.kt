package com.rafiramadhan.komikbrowser.proxy

import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProxyTesterTest {
    private val proxy = ProxyConfig(
        id = "p1",
        name = "Proxy Satu",
        type = ProxyType.SOCKS5,
        host = "127.0.0.1",
        port = 1080,
        username = "u",
        password = "p",
    )

    @Test fun parserOkIsSuccess() {
        assertTrue(ProxyTestResultParser.parse("""{"ok":true}""").isSuccess)
    }

    @Test fun parserErrorSurfacesMessage() {
        val result = ProxyTestResultParser.parse("""{"ok":false,"error":"auth gagal"}""")
        assertTrue(result.isFailure)
        assertEquals("auth gagal", result.exceptionOrNull()?.message)
    }

    @Test fun parserBrokenJsonIsFailureWithMessage() {
        val broken = ProxyTestResultParser.parse("bukan json")
        assertTrue(broken.isFailure)
        assertTrue(broken.exceptionOrNull()?.message.orEmpty().isNotBlank())

        val missingError = ProxyTestResultParser.parse("""{"ok":false}""")
        assertTrue(missingError.isFailure)
        assertTrue(missingError.exceptionOrNull()?.message.orEmpty().isNotBlank())
    }

    @Test fun testerPassesProxyJsonToNativeAndReturnsSuccess() = runTest {
        var received: String? = null
        val tester = ProxyTester { raw ->
            received = raw
            """{"ok":true}"""
        }

        val result = tester.test(proxy)

        assertTrue(result.isSuccess)
        val json = JSONObject(received!!)
        assertEquals("socks5", json.getString("type"))
        assertEquals("127.0.0.1", json.getString("host"))
        assertEquals(1080, json.getInt("port"))
        assertEquals("u", json.getString("username"))
        assertEquals("p", json.getString("password"))
        assertEquals(proxy.toJson().toString(), received)
    }

    @Test fun testerWrapsNativeFailure() = runTest {
        val tester = ProxyTester { """{"ok":false,"error":"auth gagal"}""" }

        val result = tester.test(proxy)

        assertTrue(result.isFailure)
        assertEquals("auth gagal", result.exceptionOrNull()?.message)
    }

    @Test fun testerWrapsNativeException() = runTest {
        val tester = ProxyTester { throw IllegalStateException("native mati") }

        val result = tester.test(proxy)

        assertTrue(result.isFailure)
        assertEquals("native mati", result.exceptionOrNull()?.message)
    }
}
