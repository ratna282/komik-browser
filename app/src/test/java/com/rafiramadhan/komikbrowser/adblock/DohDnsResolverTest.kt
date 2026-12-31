package com.rafiramadhan.komikbrowser.adblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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
import java.io.ByteArrayOutputStream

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

    private fun resolver() = DohDnsResolver(OkHttpClient(), clockMs = { now })

    private fun url() = server.url("/dns-query").toString()

    private fun wireResponse(host: String, ip: ByteArray?, ttl: Long = 30L, rcode: Int = 0): ByteArray {
        val out = ByteArrayOutputStream()
        fun u16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
        fun u32(v: Long) { out.write(((v shr 24) and 0xFF).toInt()); out.write(((v shr 16) and 0xFF).toInt()); out.write(((v shr 8) and 0xFF).toInt()); out.write((v and 0xFF).toInt()) }
        u16(0x1234)
        u16(0x8180 or rcode)
        u16(1)
        u16(if (ip == null) 0 else 1)
        u16(0); u16(0)
        for (label in host.split('.')) { out.write(label.length); out.write(label.toByteArray(Charsets.UTF_8)) }
        out.write(0); u16(1); u16(1)
        if (ip != null) {
            u16(0xC00C); u16(1); u16(1); u32(ttl); u16(ip.size); out.write(ip)
        }
        return out.toByteArray()
    }

    private fun wireOk(host: String, ip: ByteArray?, ttl: Long = 30L) =
        MockResponse().setResponseCode(200)
            .setHeader("Content-Type", "application/dns-message")
            .setBody(okio.Buffer().write(wireResponse(host, ip, ttl)))

    @Test fun resolvesAddressesSendsJsonAcceptAndCachesWithinTtl() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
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

        val wireRequest: RecordedRequest = server.takeRequest()
        assertEquals("POST", wireRequest.method)
        assertEquals("application/dns-message", wireRequest.getHeader("Content-Type"))
        val request: RecordedRequest = server.takeRequest()
        assertEquals("/dns-query?name=a.test&type=A", request.path)
        assertEquals("application/dns-json", request.getHeader("Accept"))

        now += 29_000L
        val cached = resolver.lookup(url(), "a.test")
        assertEquals(first, cached)
        assertEquals(2, server.requestCount)

        now += 2_000L
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"a.test.","type":1,"TTL":60,"data":"1.2.3.4"}]}""",
            ),
        )
        val refreshed = resolver.lookup(url(), "a.test")
        assertEquals(listOf("1.2.3.4"), refreshed.addresses)
        assertEquals(4, server.requestCount)
    }

    @Test fun wireFormatPostPreservesProfilePathAndParsesAnswer() = runBlocking {
        server.enqueue(wireOk("a.test", byteArrayOf(93, -72, -40, 34), ttl = 30L))
        val resolver = resolver()

        val result = resolver.lookup(server.url("/profile-123").toString(), "a.test")

        assertFalse(result.blocked)
        assertEquals(listOf("93.184.216.34"), result.addresses)
        assertEquals(30L, result.ttlSeconds)
        val request: RecordedRequest = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/profile-123", request.path)
        assertEquals("application/dns-message", request.getHeader("Content-Type"))
        assertEquals("application/dns-message", request.getHeader("Accept"))
        val body = request.body.readByteArray()
        assertTrue(body.isNotEmpty())
        assertEquals(1, body[5].toInt())
    }

    @Test fun wireNxdomainAndSinkholeAreBlocked() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "application/dns-message")
                .setBody(okio.Buffer().write(wireResponse("nx.test", null, rcode = 3))),
        )
        val resolver = resolver()
        assertTrue(resolver.lookup(url(), "nx.test").blocked)

        server.enqueue(wireOk("z.test", byteArrayOf(0, 0, 0, 0)))
        val sinkhole = resolver.lookup(url(), "z.test")
        assertTrue(sinkhole.blocked)
        assertTrue(sinkhole.addresses.isEmpty())
        assertEquals(2, server.requestCount)
    }

    @Test fun nxdomainAndSinkholeAnswersAreBlocked() = runBlocking {
        val resolver = resolver()
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("""{"Status":3}"""))
        assertTrue(resolver.lookup(url(), "nx.test").blocked)

        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"z.test.","type":1,"TTL":60,"data":"0.0.0.0"}]}""",
            ),
        )
        val zero = resolver.lookup(url(), "z.test")
        assertTrue(zero.blocked)
        assertTrue(zero.addresses.isEmpty())

        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"z6.test.","type":28,"TTL":60,"data":"::"}]}""",
            ),
        )
        assertTrue(resolver.lookup(url(), "z6.test").blocked)
    }

    @Test fun noErrorWithoutAddressesIsNotTreatedAsBlocked() = runBlocking {
        val resolver = resolver()
        // JSON: NOERROR tanpa Answer (mis. hanya CNAME atau tipe A tidak tersedia)
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("""{"Status":0}"""))
        val emptyJson = resolver.lookup(url(), "kosong.test")
        assertFalse(emptyJson.blocked)
        assertTrue(emptyJson.addresses.isEmpty())

        // JSON: hanya CNAME, tidak ada A/AAAA
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"alias.test.","type":5,"TTL":60,"data":"target.test."}]}""",
            ),
        )
        val cnameOnly = resolver.lookup(url(), "alias.test")
        assertFalse(cnameOnly.blocked)
        assertTrue(cnameOnly.addresses.isEmpty())

        // Wire: NOERROR tanpa jawaban A/AAAA
        server.enqueue(wireOk("kosongwire.test", null))
        val emptyWire = resolver.lookup(url(), "kosongwire.test")
        assertFalse(emptyWire.blocked)
        assertTrue(emptyWire.addresses.isEmpty())
    }

    @Test fun httpErrorInvalidJsonAndMissingCacheAreHandled() = runBlocking {
        val resolver = resolver()
        server.enqueue(MockResponse().setResponseCode(404).setBody("not found"))
        server.enqueue(MockResponse().setResponseCode(500).setBody("err"))
        val httpError = runCatching { resolver.lookup(url(), "a.test") }.exceptionOrNull()
        assertTrue(httpError is AdblockException)
        assertTrue(httpError!!.message!!.contains("HTTP 500"))

        server.enqueue(MockResponse().setResponseCode(404).setBody("not found"))
        server.enqueue(MockResponse().setBody("bukan json"))
        val invalid = runCatching { resolver.lookup(url(), "b.test") }.exceptionOrNull()
        assertTrue(invalid is AdblockException)
        assertTrue(invalid!!.message!!.contains("tidak valid"))

        assertNull(resolver.cached("tidak-ada.test"))
    }

    @Test fun connectionErrorMessagesDistinguishSslAndTimeout() {
        assertTrue(
            dohConnectionErrorMessage(javax.net.ssl.SSLHandshakeException("bad cert"))
                .contains("Sertifikat SSL"),
        )
        assertTrue(
            dohConnectionErrorMessage(java.net.SocketTimeoutException("timeout"))
                .contains("kehabisan waktu"),
        )
        assertEquals(
            "Gagal menghubungi server DNS.",
            dohConnectionErrorMessage(java.io.IOException("boom")),
        )
    }

    @Test fun negativeCacheClampsTtlWithinSafeBounds() = runBlocking {
        val resolver = resolver()
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("""{"Status":3}"""))
        val nx = resolver.lookup(url(), "nx.test")
        assertTrue(nx.blocked)
        assertTrue(nx.ttlSeconds in 30L..300L)

        server.enqueue(
            MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "application/dns-message")
                .setBody(okio.Buffer().write(wireResponse("long.test", null, ttl = 90_000, rcode = 3))),
        )
        val clamped = resolver.lookup(url(), "long.test")
        assertTrue(clamped.blocked)
        assertTrue(clamped.ttlSeconds in 30L..300L)
    }

    @Test fun inFlightLookupsToSameHostSendSingleDohQuery() = runBlocking {
        server.enqueue(wireOk("same.test", byteArrayOf(1, 2, 3, 4)))
        val resolver = resolver()
        val results = kotlinx.coroutines.coroutineScope {
            (1..4).map {
                async(Dispatchers.IO) {
                    resolver.lookup(url(), "same.test")
                }
            }.map { it.await() }
        }
        assertTrue(results.all { it.addresses == listOf("1.2.3.4") })
        assertEquals(1, server.requestCount)
    }

    @Test fun testAdBlockingQueriesCanonicalAdHostAndBypassesCache() = runBlocking {
        server.enqueue(wireOk("doubleclick.net", byteArrayOf(0, 0, 0, 0)))
        val resolver = resolver()
        val blocked = resolver.testAdBlocking(url())
        assertTrue(blocked.blocked)
        val first = server.takeRequest()
        assertEquals("POST", first.method)
        assertTrue(first.body.readUtf8().contains("doubleclick"))

        server.enqueue(wireOk("doubleclick.net", byteArrayOf(8, 8, 8, 8)))
        assertFalse(resolver.testAdBlocking(url()).blocked)
        assertEquals(2, server.requestCount)
    }

    @Test fun persistentCacheStoreSurvivesNewResolverInstance() = runBlocking {
        val store = com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore()
        val cacheStore = DnsCacheStore(store, clockMs = { now })
        val first = DohDnsResolver(OkHttpClient(), clockMs = { now }, cacheStore = cacheStore)
        server.enqueue(wireOk("persist.test", byteArrayOf(9, 9, 9, 9)))
        assertFalse(first.lookup(url(), "persist.test").blocked)
        val second = DohDnsResolver(OkHttpClient(), clockMs = { now }, cacheStore = DnsCacheStore(store, clockMs = { now }))
        assertEquals(listOf("9.9.9.9"), second.lookup(url(), "persist.test").addresses)
        assertEquals(1, server.requestCount)
        second.clearCache()
        assertNull(DohDnsResolver(OkHttpClient(), clockMs = { now }, cacheStore = DnsCacheStore(store, clockMs = { now })).cached("persist.test"))
    }

    @Test fun cachedReturnsEntryUntilExpiryAndClearCacheEmpties() = runBlocking {
        val resolver = resolver()
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(
            MockResponse().setBody(
                """{"Status":0,"Answer":[{"name":"c.test.","type":1,"TTL":10,"data":"5.6.7.8"}]}""",
            ),
        )
        resolver.lookup(url(), "c.test")
        assertNotNull(resolver.cached("c.test"))
        now += 11_000L
        assertNull(resolver.cached("c.test"))

        server.enqueue(MockResponse().setResponseCode(404))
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
