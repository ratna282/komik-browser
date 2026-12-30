package com.rafiramadhan.komikbrowser.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.VpnService

class BrowserVpnService : VpnService() {
    private var tunnelHandle: Long = 0L

    override fun onCreate() {
        super.onCreate()
        activeService = this
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTunnel()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startForeground(NOTIFICATION_ID, buildNotification())
                val raw = intent.getStringExtra(EXTRA_CONFIG)
                val config = raw?.let { runCatching { VpnConfig.fromJson(it) }.getOrNull() }
                if (config == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startTunnel(config)
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun startTunnel(config: VpnConfig) {
        stopTunnel()
        val builder = Builder()
            .setSession("Komik Browser")
            .setMtu(1500)
            .addAddress("10.111.222.1", 32)
            .addDnsServer("10.111.222.2")
        if (config.mode == VpnMode.FULL) {
            builder.addRoute("0.0.0.0", 0)
            builder.addAddress("fd00:0:0:1::1", 64)
            builder.addRoute("::", 0)
        } else {
            builder.addRoute("10.111.222.2", 32)
        }
        val tun = builder.establish()
        if (tun == null) {
            stopSelf()
            return
        }
        val fd = tun.detachFd()
        val handle = runCatching { NativeCore.startVpn(fd, config.toJson()) }.getOrDefault(0L)
        if (handle == 0L) {
            stopSelf()
            return
        }
        tunnelHandle = handle
    }

    private fun stopTunnel() {
        val handle = tunnelHandle
        if (handle != 0L) {
            tunnelHandle = 0L
            runCatching { NativeCore.stopVpn(handle) }
        }
    }

    override fun onRevoke() {
        stopTunnel()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "VPN", NotificationManager.IMPORTANCE_LOW)
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Komik Browser")
            .setContentText("Perlindungan jaringan aktif")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()

    companion object {
        const val ACTION_START = "com.rafiramadhan.komikbrowser.action.START_VPN"
        const val ACTION_STOP = "com.rafiramadhan.komikbrowser.action.STOP_VPN"
        const val EXTRA_CONFIG = "config"
        private const val CHANNEL_ID = "vpn"
        private const val NOTIFICATION_ID = 1

        @Volatile
        var activeService: BrowserVpnService? = null

        fun start(context: Context, config: VpnConfig) {
            val intent = Intent(context, BrowserVpnService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_CONFIG, config.toJson())
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BrowserVpnService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
                .onFailure { context.stopService(Intent(context, BrowserVpnService::class.java)) }
        }
    }
}
