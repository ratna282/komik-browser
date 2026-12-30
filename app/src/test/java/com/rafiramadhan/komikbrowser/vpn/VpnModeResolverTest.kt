package com.rafiramadhan.komikbrowser.vpn

import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import com.rafiramadhan.komikbrowser.proxy.ProxyType
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VpnModeResolverTest {
    private val dohUrl = "https://abc.doh.ublockdns.com/dns-query?k=1"
    private val proxy = ProxyConfig(
        id = "p1",
        name = "Proxy Satu",
        type = ProxyType.HTTP,
        host = "127.0.0.1",
        port = 8080,
    )

    private fun settings(
        adblockEnabled: Boolean = false,
        dohUrl: String = "",
        proxyEnabled: Boolean = false,
        activeProxyId: String? = null,
    ) = BrowserSettings(
        adblockEnabled = adblockEnabled,
        dohUrl = dohUrl,
        proxyEnabled = proxyEnabled,
        activeProxyId = activeProxyId,
    )

    @Test fun noTogglesStops() {
        assertEquals(VpnResolution.Stop, VpnModeResolver.resolve(settings(), listOf(proxy)))
    }

    @Test fun adblockWithValidDohStartsDnsOnly() {
        val resolution = VpnModeResolver.resolve(
            settings(adblockEnabled = true, dohUrl = dohUrl),
            emptyList(),
        )
        assertEquals(
            VpnResolution.Start(VpnConfig(VpnMode.DNS_ONLY, dohUrl, null)),
            resolution,
        )
    }

    @Test fun adblockWithPresetDnsStartsDnsOnlyWithPresetUrl() {
        val google = "https://dns.google/dns-query"
        val resolution = VpnModeResolver.resolve(
            settings(adblockEnabled = true, dohUrl = google),
            emptyList(),
        )
        assertEquals(
            VpnResolution.Start(VpnConfig(VpnMode.DNS_ONLY, google, null)),
            resolution,
        )
    }

    @Test fun adblockWithEmptyDohStops() {
        assertEquals(
            VpnResolution.Stop,
            VpnModeResolver.resolve(
                settings(adblockEnabled = true, dohUrl = ""),
                emptyList(),
            ),
        )
    }

    @Test fun proxyOnlyStartsFullWithFallbackDoh() {
        val resolution = VpnModeResolver.resolve(
            settings(proxyEnabled = true, activeProxyId = "p1"),
            listOf(proxy),
        )
        assertEquals(
            VpnResolution.Start(
                VpnConfig(VpnMode.FULL, UblockDnsPolicy.FALLBACK_DOH_URL, proxy),
            ),
            resolution,
        )
    }

    @Test fun proxyAndAdblockStartsFullWithConfiguredDoh() {
        val resolution = VpnModeResolver.resolve(
            settings(
                adblockEnabled = true,
                dohUrl = dohUrl,
                proxyEnabled = true,
                activeProxyId = "p1",
            ),
            listOf(proxy),
        )
        assertEquals(
            VpnResolution.Start(VpnConfig(VpnMode.FULL, dohUrl, proxy)),
            resolution,
        )
    }

    @Test fun proxyEnabledWithoutActiveProxyIsError() {
        assertEquals(
            VpnResolution.Error("Pilih proxy dulu."),
            VpnModeResolver.resolve(
                settings(proxyEnabled = true, activeProxyId = null),
                listOf(proxy),
            ),
        )
    }

    @Test fun adblockWithoutProxyIsDnsOnly() {
        val resolution = VpnModeResolver.resolve(
            settings(adblockEnabled = true, dohUrl = dohUrl, proxyEnabled = false),
            listOf(proxy),
        )
        assertEquals(
            VpnResolution.Start(VpnConfig(VpnMode.DNS_ONLY, dohUrl, null)),
            resolution,
        )
    }

    @Test fun vpnConfigRequiresHttpsAndProxyForFullMode() {
        assertThrows(IllegalArgumentException::class.java) {
            VpnConfig(VpnMode.DNS_ONLY, "http://abc.ublockdns.com/dns-query")
        }
        assertThrows(IllegalArgumentException::class.java) {
            VpnConfig(VpnMode.FULL, dohUrl, null)
        }
    }
}
