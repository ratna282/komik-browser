package com.rafiramadhan.komikbrowser.vpn

import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import com.rafiramadhan.komikbrowser.settings.BrowserSettings

sealed interface VpnResolution {
    data object Stop : VpnResolution
    data class Start(val config: VpnConfig) : VpnResolution
    data class Error(val message: String) : VpnResolution
}

object VpnModeResolver {
    fun resolve(settings: BrowserSettings, proxies: List<ProxyConfig>): VpnResolution {
        val hasValidAdblockDoh =
            settings.adblockEnabled && UblockDnsPolicy.isValidDohUrl(settings.dohUrl)

        if (settings.proxyEnabled) {
            val proxyId = settings.activeProxyId
                ?: return VpnResolution.Error("Pilih proxy dulu.")
            val proxy = proxies.firstOrNull { it.id == proxyId }
                ?: return VpnResolution.Error("Pilih proxy dulu.")
            val dohUrl = if (hasValidAdblockDoh) settings.dohUrl.trim() else UblockDnsPolicy.FALLBACK_DOH_URL
            return VpnResolution.Start(VpnConfig(VpnMode.FULL, dohUrl, proxy))
        }

        if (hasValidAdblockDoh) {
            return VpnResolution.Start(
                VpnConfig(VpnMode.DNS_ONLY, settings.dohUrl.trim(), null),
            )
        }
        return VpnResolution.Stop
    }
}
