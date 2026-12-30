package com.rafiramadhan.komikbrowser.vpn

object NativeCore {
    init {
        System.loadLibrary("browser_core")
    }

    external fun validateDoh(dohUrl: String): String
}
