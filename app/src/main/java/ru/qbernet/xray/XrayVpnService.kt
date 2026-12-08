package ru.qbernet.xray

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import java.io.File

class XrayVpnService : VpnService() {

    companion object {
        const val ACTION_START = "ru.qbernet.xray.START"
        const val ACTION_STOP = "ru.qbernet.xray.STOP"
        private const val CHANNEL = "qbernet_xray"
        private const val NOTIFICATION_ID = 4101
        private const val CONFIG_FILE = "xray-config.json"
    }

    private var tun: ParcelFileDescriptor? = null
    private var starting = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopVpn()
            ACTION_START -> startVpn()
            else -> if (tun == null) stopSelf()
        }
        return START_STICKY
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun startVpn() {
        if (tun != null || starting) return
        starting = true
        XrayState.status.value = XrayStatus.Starting
        XrayState.error.value = null
        startForeground(NOTIFICATION_ID, notification("РџРѕРґРєР»СЋС‡РµРЅРёРµвЂ¦"))

        Thread({
            try {
                val store = XrayStore(this)
                val settings = store.loadSettings()
                val profiles = store.loadProfiles()
                val selectedId = store.selectedId
                val profile = profiles.firstOrNull { it.id == selectedId }
                    ?: profiles.firstOrNull()
                    ?: error("РќРµС‚ РїСЂРѕС„РёР»СЏ РґР»СЏ РїРѕРґРєР»СЋС‡РµРЅРёСЏ")
                val routing = HappRouting.preset(settings.routingPreset, settings.customRouting)
                val config = XrayConfig.build(profile, settings, routing)
                runCatching {
                    File(filesDir, "xray-config-debug.json").writeText(config)
                }
                android.util.Log.d("QberNetXray", "config: ${config.take(4000)}")

                val builder = Builder()
                    .setSession("QberNet Xray")
                    .setMtu(settings.mtu.coerceIn(1280, 9000))
                    .addAddress("172.19.0.1", 30)
                    .addRoute("0.0.0.0", 0)
                    .addDnsServer("1.1.1.1")
                if (settings.ipv6) {
                    builder.addAddress("fdfe:dcba:9876::1", 126)
                    builder.addRoute("::", 0)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    builder.setMetered(false)
                }
                applySplitTunneling(builder, settings)
                val descriptor = builder.establish()
                    ?: error("Android РЅРµ РІС‹РґР°Р» СЂР°Р·СЂРµС€РµРЅРёРµ РЅР° VPN")

                val startError = XrayEngine.start(this, config, descriptor.fd)
                if (startError != null) {
                    descriptor.close()
                    throw IllegalStateException(startError)
                }
                tun = descriptor
                watchNetwork()
                starting = false
                XrayState.status.value = XrayStatus.Connected
                updateNotification(profile.name)
            } catch (error: Exception) {
                android.util.Log.e("QberNetXray", "vpn start failed: ${error.message}", error)
                starting = false
                XrayState.error.value = error.message ?: error.toString()
                XrayState.status.value = XrayStatus.Error
                stopVpn()
            }
        }, "qbernet-xray-start").start()
    }

    private fun applySplitTunneling(builder: Builder, settings: XraySettings) {
        val selected = settings.splitApps.filter { it != packageName }
        try {
            when (settings.splitMode) {
                "include" -> {
                    if (selected.isEmpty()) {
                        builder.addDisallowedApplication(packageName)
                    } else {
                        selected.forEach { pkg ->
                            runCatching { builder.addAllowedApplication(pkg) }
                        }
                    }
                }
                "exclude" -> {
                    builder.addDisallowedApplication(packageName)
                    selected.forEach { pkg ->
                        runCatching { builder.addDisallowedApplication(pkg) }
                    }
                }
                else -> builder.addDisallowedApplication(packageName)
            }
        } catch (error: Exception) {
            android.util.Log.w("QberNetXray", "split tunneling failed", error)
            runCatching { builder.addDisallowedApplication(packageName) }
        }
    }

    private fun stopVpn() {
        starting = false
        runCatching { XrayEngine.stop() }
        runCatching { tun?.close() }
        tun = null
        closeNetworkWatch()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        XrayState.status.value = XrayStatus.Stopped
        stopSelf()
    }

    private fun watchNetwork() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        closeNetworkWatch()
        val manager = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                setUnderlyingNetworks(arrayOf(network))
            }

            override fun onLost(network: Network) {
                setUnderlyingNetworks(null)
            }
        }
        runCatching {
            manager.registerNetworkCallback(request, callback)
            networkCallback = callback
        }
    }

    private fun closeNetworkWatch() {
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching {
            getSystemService(ConnectivityManager::class.java)
                ?.unregisterNetworkCallback(callback)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL,
            getString(R.string.vpn_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.vpn_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, XrayVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_qbernet)
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, "РћС‚РєР»СЋС‡РёС‚СЊ", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateNotification(text: String) {
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, notification(text))
        }
    }
}

