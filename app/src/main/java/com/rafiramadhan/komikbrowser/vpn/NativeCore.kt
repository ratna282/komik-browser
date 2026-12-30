package com.rafiramadhan.komikbrowser.vpn

object NativeCore {
    init {
        System.loadLibrary("browser_core")
    }

    external fun validateDoh(dohUrl: String): String

    external fun testProxy(proxyJson: String): String

    external fun startVpn(fd: Int, configJson: String): Long

    external fun stopVpn(handle: Long)
}
