package com.rafiramadhan.komikbrowser.adblock

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DohDnsResolverTest {
    private lateinit var server: MockWebServer
    private var now = 10_000L

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun resolver() = DohDnsResolver(OkHttpClient()) { now }

    private fun url() = server.url("/dns-query").toString()

    @Test fun resolvesAddressesSendsJsonAcceptAndCachesWithinTtl() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"a.test.","type":1,"TTL":30,"data":"93.184.216.34"}]}""",
            ),
        )
        val resolver = resolver()

        val first = resolver.lookup(url(), "a.test")
        assertFalse(first.blocked)
        assertEquals(listOf("93.184.216.34"), first.addresses)
        assertEquals(30L, first.ttlSeconds)

        val request: RecordedRequest = server.takeRequest()
        assertEquals("/dns-query?name=a.test&type=A", request.path)
        assertEquals("application/dns-json", request.getHeader("Accept"))

        now += 29_000L
        val cached = resolver.lookup(url(), "a.test")
        assertEquals(first, cached)
        assertEquals(1, server.requestCount)

        now += 2_000L
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"a.test.","type":1,"TTL":60,"data":"1.2.3.4"}]}""",
            ),
        )
        val refreshed = resolver.lookup(url(), "a.test")
        assertEquals(listOf("1.2.3.4"), refreshed.addresses)
        assertEquals(2, server.requestCount)
    }

    @Test fun nxdomainZeroAddressAndEmptyAnswersAreBlocked() = runBlocking {
        val resolver = resolver()
        server.enqueue(MockResponse().setBody("""{"Status":3}"""))
        assertTrue(resolver.lookup(url(), "nx.test").blocked)

        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"z.test.","type":1,"TTL":60,"data":"0.0.0.0"}]}""",
            ),
        )
        val zero = resolver.lookup(url(), "z.test")
        assertTrue(zero.blocked)
        assertTrue(zero.addresses.isEmpty())

        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"z6.test.","type":28,"TTL":60,"data":"::"}]}""",
            ),
        )
        assertTrue(resolver.lookup(url(), "z6.test").blocked)

        server.enqueue(MockResponse().setBody("""{"Status":0}"""))
        assertTrue(resolver.lookup(url(), "kosong.test").blocked)
    }

    @Test fun httpErrorInvalidJsonAndMissingCacheAreHandled() = runBlocking {
        val resolver = resolver()
        server.enqueue(MockResponse().setResponseCode(500).setBody("err"))
        val httpError = runCatching { resolver.lookup(url(), "a.test") }.exceptionOrNull()
        assertTrue(httpError is AdblockException)
        assertTrue(httpError!!.message!!.contains("HTTP 500"))

        server.enqueue(MockResponse().setBody("bukan json"))
        val invalid = runCatching { resolver.lookup(url(), "b.test") }.exceptionOrNull()
        assertTrue(invalid is AdblockException)
        assertTrue(invalid!!.message!!.contains("tidak valid"))

        assertNull(resolver.cached("tidak-ada.test"))
    }

    @Test fun cachedReturnsEntryUntilExpiryAndClearCacheEmpties() = runBlocking {
        val resolver = resolver()
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"c.test.","type":1,"TTL":10,"data":"5.6.7.8"}]}""",
            ),
        )
        resolver.lookup(url(), "c.test")
        assertNotNull(resolver.cached("c.test"))
        now += 11_000L
        assertNull(resolver.cached("c.test"))

        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"d.test.","type":1,"TTL":60,"data":"5.6.7.8"}]}""",
            ),
        )
        resolver.lookup(url(), "d.test")
        resolver.clearCache()
        assertNull(resolver.cached("d.test"))
    }
}
