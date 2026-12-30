package com.rafiramadhan.komikbrowser.proxy

import com.rafiramadhan.komikbrowser.settings.InMemoryKeyValueStore
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProxyStoreTest {
    private val kv = InMemoryKeyValueStore()
    private val store = ProxyStore(kv)

    private fun http(id: String) = ProxyConfig(
        id = id,
        name = "Proxy $id",
        type = ProxyType.HTTP,
        host = "127.0.0.1",
        port = 8080,
    )

    private fun socks(id: String, user: String? = "u", pass: String? = "p") = ProxyConfig(
        id = id,
        name = "Socks $id",
        type = ProxyType.SOCKS5,
        host = "10.0.0.2",
        port = 1080,
        username = user,
        password = pass,
    )

    @Test fun saveKeepsOrderAcrossTwoProxies() {
        store.save(http("a"))
        store.save(socks("b"))

        val all = store.all()
        assertEquals(listOf("a", "b"), all.map { it.id })
        assertEquals(http("a"), all[0])
        assertEquals(socks("b"), all[1])
    }

    @Test fun updateByIdReplacesWithoutDuplicating() {
        store.save(http("a"))
        store.save(socks("b"))
        val updated = http("a").copy(name = "Baru", port = 3128)

        store.save(updated)

        val all = store.all()
        assertEquals(2, all.size)
        assertEquals(listOf("a", "b"), all.map { it.id })
        assertEquals(updated, all[0])
        assertEquals("http", JSONArray(kv.getString("proxies_v1")!!).getJSONObject(0).getString("type"))
    }

    @Test fun removeDeletesOnlyMatchingId() {
        store.save(http("a"))
        store.save(socks("b"))

        store.remove("a")

        assertEquals(listOf("b"), store.all().map { it.id })
        assertNull(store.byId("a"))
        assertEquals("b", store.byId("b")?.id)
    }

    @Test fun byIdReturnsNullWhenMissing() {
        assertNull(store.byId("tidak-ada"))
        store.save(http("a"))
        assertNull(store.byId("tidak-ada"))
    }

    @Test fun corruptJsonReturnsEmptyList() {
        kv.putString("proxies_v1", "{rusak")
        assertTrue(store.all().isEmpty())

        kv.putString("proxies_v1", "bukan json")
        assertTrue(store.all().isEmpty())

        kv.putString("proxies_v1", "{\"bukan\":\"array\"}")
        assertTrue(store.all().isEmpty())
    }

    @Test fun invalidEntriesAreSkipped() {
        kv.putString(
            "proxies_v1",
            """[{"id":"ok","name":"Ok","type":"http","host":"h","port":80},{"id":"buruk","name":"X","type":"ftp","host":"h","port":21},42]""",
        )
        assertEquals(listOf("ok"), store.all().map { it.id })
    }

    @Test fun configJsonRoundTripsTypeAndOptionalCredentials() {
        val json = socks("s").toJson()
        assertEquals("socks5", json.getString("type"))
        assertEquals(1080, json.getInt("port"))
        assertEquals("u", json.getString("username"))
        assertEquals("p", json.getString("password"))
        assertEquals(socks("s"), ProxyConfig.fromJson(json))

        val noCreds = http("h")
        val noCredsJson = noCreds.toJson()
        assertEquals("http", noCredsJson.getString("type"))
        assertTrue(noCredsJson.isNull("username"))
        assertTrue(noCredsJson.isNull("password"))
        assertEquals(noCreds, ProxyConfig.fromJson(noCredsJson))
    }
}
