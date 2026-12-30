package com.rafiramadhan.komikbrowser.vpn

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import com.rafiramadhan.komikbrowser.settings.BrowserSettings

class VpnManager(context: Context) {
    private val appContext: Context = context.applicationContext ?: context
    private var pendingConfig: VpnConfig? = null
    var runningConfigJson: String? = null
        private set

    fun sync(settings: BrowserSettings, proxies: List<ProxyConfig>): VpnResolution {
        return when (val resolution = VpnModeResolver.resolve(settings, proxies)) {
            VpnResolution.Stop -> {
                pendingConfig = null
                runningConfigJson = null
                BrowserVpnService.stop(appContext)
                resolution
            }
            is VpnResolution.Error -> resolution
            is VpnResolution.Start -> {
                val config = resolution.config
                val configJson = config.toJson()
                if (runningConfigJson == configJson) {
                    return resolution
                }
                if (VpnService.prepare(appContext) != null) {
                    pendingConfig = config
                    return resolution
                }
                pendingConfig = null
                if (runningConfigJson != null) {
                    BrowserVpnService.stop(appContext)
                }
                BrowserVpnService.start(appContext, config)
                runningConfigJson = configJson
                resolution
            }
        }
    }

    fun hasPendingConsent(): Boolean = pendingConfig != null

    fun onConsentResult(granted: Boolean) {
        val config = pendingConfig
        pendingConfig = null
        if (!granted || config == null) return
        val configJson = config.toJson()
        if (runningConfigJson != null && runningConfigJson != configJson) {
            BrowserVpnService.stop(appContext)
        }
        BrowserVpnService.start(appContext, config)
        runningConfigJson = configJson
    }
}

@Composable
fun rememberVpnConsentLauncher(
    vpnManager: VpnManager?,
    onResult: (Boolean) -> Unit = {},
): ManagedActivityResultLauncher<Intent, ActivityResult> {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val granted = result.resultCode == Activity.RESULT_OK
        vpnManager?.onConsentResult(granted)
        onResult(granted)
    }
    return launcher
}
