package ru.qbernet.mobile.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import io.nekohasekai.libbox.BoxService
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.RoutePrefix
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import ru.qbernet.mobile.MainActivity
import ru.qbernet.mobile.R
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.data.SessionStore
import java.io.File
import java.net.NetworkInterface as JavaNetworkInterface

class QberNetVpnService : VpnService() {

    companion object {
        const val ACTION_START = "ru.qbernet.mobile.vpn.START"
        const val ACTION_STOP = "ru.qbernet.mobile.vpn.STOP"
        const val CONFIG_FILE = "vpn-config.json"
        private const val TAG = "QberNetVpn"
        private const val CHANNEL_ID = "qbernet_vpn"
        private const val NOTIFICATION_ID = 3001
    }

    private var boxService: BoxService? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var interfaceListener: InterfaceUpdateListener? = null
    private var underlyingInterface: String? = null
    private var underlyingIndex: Int = 0
    private var starting = false
    private lateinit var settings: AppSettings
    lateinit var connectivityManager: ConnectivityManager
    private val platformInterface by lazy { QberNetPlatformInterface(this) }

    override fun onCreate() {
        super.onCreate()
        settings = SessionStore(this).loadSettings()
        connectivityManager = getSystemService(ConnectivityManager::class.java)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopVpn()
            ACTION_START -> startVpn()
            else -> if (boxService == null) stopSelf()
        }
        return START_STICKY
    }

    override fun onRevoke() {
        LogStore.add("VPN отозван системой")
        stopVpn()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun startVpn() {
        if (boxService != null || starting) return
        starting = true
        VpnState.starting()
        captureUnderlyingInterface()
        startForegroundCompat(buildNotification("Подключение…"))
        LogStore.add("Запуск VPN")
        Thread({
            try {
                val configFile = File(filesDir, CONFIG_FILE)
                if (!configFile.isFile) {
                    throw IllegalStateException("Конфигурация VPN не найдена")
                }
                val config = configFile.readText()
                val service = Libbox.newService(config, platformInterface)
                service.start()
                boxService = service
                starting = false
                VpnState.connected()
                updateNotification("Подключено")
                LogStore.add("VPN подключён")
            } catch (error: Exception) {
                starting = false
                val message = error.message ?: error.toString()
                LogStore.add("Ошибка VPN: $message")
                VpnState.failed(message)
                stopVpn()
            }
        }, "qbernet-vpn-start").start()
    }

    private fun stopVpn() {
        starting = false
        runCatching { boxService?.close() }
        boxService = null
        runCatching { tunInterface?.close() }
        tunInterface = null
        closeDefaultInterfaceMonitor()
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        VpnState.stopped()
        stopSelf()
    }

    fun establishTun(options: TunOptions): Int {
        val builder = Builder()
            .setSession("QberNet")
            .setMtu(options.mtu.takeIf { it in 1200..9000 } ?: settings.mtu)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        if (settings.allowLan) {
            builder.allowBypass()
        }

        val inet4 = options.inet4Address.safeList()
        val inet6 = if (settings.ipv6) options.inet6Address.safeList() else emptyList()
        inet4.forEach { prefix -> builder.addAddress(prefix.address(), prefix.prefix()) }
        inet6.forEach { prefix -> builder.addAddress(prefix.address(), prefix.prefix()) }

        if (options.autoRoute) {
            val routes4 = (
                options.inet4RouteAddress.safeList() +
                    options.inet4RouteRange.safeList()
                ).distinctBy { "${it.address()}/${it.prefix()}" }
            routes4.forEach { builder.addRoute(it.address(), it.prefix()) }
            if (routes4.none { it.prefix() == 0 }) {
                builder.addRoute("0.0.0.0", 0)
            }

            if (settings.ipv6) {
                val routes6 = (
                    options.inet6RouteAddress.safeList() +
                        options.inet6RouteRange.safeList()
                    ).distinctBy { "${it.address()}/${it.prefix()}" }
                routes6.forEach { builder.addRoute(it.address(), it.prefix()) }
                if (routes6.none { it.prefix() == 0 }) {
                    runCatching { builder.addRoute("::", 0) }
                }
            }

            val dns = options.dnsServerAddress?.value
            if (!dns.isNullOrBlank()) {
                runCatching { builder.addDnsServer(dns) }
            }
        }

        val split = SplitTunnel.resolve(
            mode = settings.splitMode,
            selected = settings.splitApps,
            selfPackage = packageName,
            includeExtra = options.includePackage.safeList(),
            excludeExtra = options.excludePackage.safeList(),
        )
        split.allowed.forEach { app ->
            runCatching { builder.addAllowedApplication(app) }
                .onFailure { Log.w(TAG, "addAllowedApplication $app", it) }
        }
        split.disallowed.forEach { app ->
            runCatching { builder.addDisallowedApplication(app) }
                .onFailure { Log.w(TAG, "addDisallowedApplication $app", it) }
        }
        if (split.allowed.isNotEmpty() || split.disallowed.isNotEmpty()) {
            LogStore.add(
                "Split tunneling: ${settings.splitMode.name}, " +
                    "allowed=${split.allowed.size}, disallowed=${split.disallowed.size}",
            )
        }

        val pfd = builder.establish()
            ?: error("Android не выдал разрешение на VPN")
        runCatching { tunInterface?.close() }
        tunInterface = pfd
        LogStore.add("TUN создан: ${options.mtu} MTU")
        return pfd.fd
    }

    fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        closeDefaultInterfaceMonitor()
        interfaceListener = listener
        reportUnderlyingInterface()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = notifyDefault(network)

            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: android.net.LinkProperties,
            ) {
                notifyDefault(network)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                notifyDefault(network)
            }

            override fun onLost(network: Network) {
                reportUnderlyingInterface()
            }
        }
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
            networkCallback = callback
            captureUnderlyingInterface()
            reportUnderlyingInterface()
        }.onFailure {
            Log.w(TAG, "underlying network callback", it)
            runCatching {
                connectivityManager.registerDefaultNetworkCallback(callback)
                networkCallback = callback
                captureUnderlyingInterface()
                reportUnderlyingInterface()
            }
        }
    }

    private fun captureUnderlyingInterface() {
        val network = connectivityManager.activeNetwork ?: return
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return
        val name = connectivityManager.getLinkProperties(network)?.interfaceName ?: return
        if (name.isBlank() || name.startsWith("tun")) return
        underlyingInterface = name
        underlyingIndex = runCatching {
            JavaNetworkInterface.getByName(name)?.index ?: 0
        }.getOrDefault(0)
        LogStore.add("Сетевой интерфейс: $name #$underlyingIndex")
    }

    private fun reportUnderlyingInterface() {
        val listener = interfaceListener ?: return
        val name = underlyingInterface ?: return
        if (name.isBlank() || name.startsWith("tun")) return
        LogStore.add("Default interface -> $name #$underlyingIndex")
        listener.updateDefaultInterface(name, underlyingIndex, false, false)
    }

    private fun notifyDefault(network: Network) {
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return
        val properties = connectivityManager.getLinkProperties(network) ?: return
        val name = properties.interfaceName ?: return
        if (name.isBlank() || name.startsWith("tun")) return
        underlyingInterface = name
        underlyingIndex = runCatching {
            JavaNetworkInterface.getByName(name)?.index ?: 0
        }.getOrDefault(0)
        val expensive = !capabilities.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
        )
        interfaceListener?.updateDefaultInterface(name, underlyingIndex, expensive, false)
    }

    fun closeDefaultInterfaceMonitor() {
        interfaceListener = null
        networkCallback?.let { callback ->
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.vpn_channel_description)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_qbernet)
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateNotification(text: String) {
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun RoutePrefixIterator?.safeList(): List<RoutePrefix> {
        if (this == null) return emptyList()
        val result = mutableListOf<RoutePrefix>()
        while (runCatching { hasNext() }.getOrDefault(false)) {
            val next = runCatching { next() }.getOrNull() ?: break
            result.add(next)
        }
        return result
    }

    private fun StringIterator?.safeList(): List<String> {
        if (this == null) return emptyList()
        val result = mutableListOf<String>()
        while (runCatching { hasNext() }.getOrDefault(false)) {
            val next = runCatching { next() }.getOrNull() ?: break
            result.add(next)
        }
        return result
    }
}
