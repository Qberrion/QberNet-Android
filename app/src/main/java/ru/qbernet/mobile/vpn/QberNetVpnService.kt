package ru.qbernet.mobile.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import ru.qbernet.mobile.MainActivity
import ru.qbernet.mobile.R
import ru.qbernet.mobile.byedpi.ByeDpiEngine
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.data.SessionStore
import ru.qbernet.mobile.widget.QberWidgetState
import ru.qbernet.mobile.widget.WidgetSnapshot
import ru.qbernet.mobile.xray.XrayEngine
import kotlinx.coroutines.runBlocking
import java.io.File

class QberNetVpnService : VpnService() {

    companion object {
        const val ACTION_START = "ru.qbernet.mobile.vpn.START"
        const val ACTION_STOP = "ru.qbernet.mobile.vpn.STOP"
        const val CONFIG_FILE = "vpn-config.json"
        private const val CHANNEL_ID = "qbernet_vpn"
        private const val NOTIFICATION_ID = 3001
    }

    @Volatile
    private var xrayRunning = false
    private var tunInterface: ParcelFileDescriptor? = null
    private var starting = false
    private lateinit var settings: AppSettings
    private var activeServer = "VPN"
    private var connectedAt = 0L
    private var statsThread: Thread? = null
    private var watchdogThread: Thread? = null

    override fun onCreate() {
        super.onCreate()
        settings = SessionStore(this).loadSettings()
        activeServer = VpnController.serverName(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopVpn()
            ACTION_START -> startVpn()
            else -> if (!xrayRunning) stopSelf()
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
        if (xrayRunning || starting) return
        starting = true
        VpnState.starting()
        startForegroundCompat(buildNotification("Подключение…", "0 B/s", "00:00"))
        LogStore.add("Запуск VPN (Xray)")
        Thread({
            try {
                val configFile = File(filesDir, CONFIG_FILE)
                if (!configFile.isFile) {
                    throw IllegalStateException("Конфигурация Xray не найдена")
                }
                val config = configFile.readText()
                val descriptor = establishTun()
                    ?: throw IllegalStateException("Android не выдал разрешение на VPN")
                val error = XrayEngine.start(this, config, descriptor.fd)
                if (error != null) {
                    descriptor.close()
                    throw IllegalStateException(error)
                }
                tunInterface = descriptor
                xrayRunning = true
                connectedAt = System.currentTimeMillis()
                starting = false
                VpnState.connected()
                updateNotification("Подключено", "0 B/s", "00:00")
                startStatsUpdates()
                startByeDpiWatchdog()
                QberWidgetState.publish(
                    this,
                    WidgetSnapshot(
                        connected = true,
                        server = activeServer,
                        speed = "0 B/s",
                        time = "00:00",
                    ),
                )
                LogStore.add("VPN подключён (Xray)")
            } catch (error: Exception) {
                starting = false
                val message = error.message ?: error.toString()
                LogStore.add("Ошибка Xray VPN: $message")
                VpnState.failed(message)
                stopVpn()
            }
        }, "qbernet-xray-start").start()
    }

    private fun establishTun(): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("QberNet Xray")
            .setMtu(settings.mtu.takeIf { it in 1200..9000 } ?: 9000)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        if (settings.allowLan) {
            builder.allowBypass()
        }
        builder.addAddress("172.19.0.1", 30)
        builder.addRoute("0.0.0.0", 0)
        builder.addDnsServer("1.1.1.1")
        if (settings.ipv6 && !VpnController.isByeDpi(this)) {
            builder.addAddress("fdfe:dcba:9876::1", 126)
            runCatching { builder.addRoute("::", 0) }
        }
        val split = SplitTunnel.resolve(
            mode = settings.splitMode,
            selected = settings.splitApps,
            selfPackage = packageName,
        )
        split.allowed.forEach { app ->
            runCatching { builder.addAllowedApplication(app) }
        }
        split.disallowed.forEach { app ->
            runCatching { builder.addDisallowedApplication(app) }
        }
        if (split.allowed.isNotEmpty() || split.disallowed.isNotEmpty()) {
            LogStore.add(
                "Split tunneling: ${settings.splitMode.name}, " +
                    "allowed=${split.allowed.size}, disallowed=${split.disallowed.size}",
            )
        }
        val pfd = builder.establish()
        if (pfd != null) {
            LogStore.add("TUN создан: ${settings.mtu} MTU")
        }
        return pfd
    }

    private fun stopVpn() {
        starting = false
        stopStatsUpdates()
        stopByeDpiWatchdog()
        runCatching { XrayEngine.stop() }
        reportXrayErrors()
        xrayRunning = false
        connectedAt = 0L
        runCatching { ByeDpiEngine.stop() }
        VpnController.clearByeDpi(this)
        runCatching { tunInterface?.close() }
        tunInterface = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        QberWidgetState.publish(
            this,
            WidgetSnapshot(connected = false, server = activeServer),
        )
        VpnState.stopped()
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.vpn_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.vpn_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(
        status: String,
        speed: String,
        time: String,
    ): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, QberNetVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val views = RemoteViews(packageName, R.layout.notification_vpn).apply {
            setTextViewText(R.id.notif_title, getString(R.string.vpn_notification_title))
            setTextViewText(R.id.notif_status, status)
            setTextViewText(R.id.notif_server, activeServer)
            setTextViewText(R.id.notif_speed, speed)
            setTextViewText(R.id.notif_time, time)
            setTextColor(
                R.id.notif_status,
                if (xrayRunning) 0xFF4ADE80.toInt() else 0xFFFBBF24.toInt(),
            )
            setOnClickPendingIntent(R.id.notif_disconnect, stop)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_qbernet)
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText(status)
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateNotification(status: String, speed: String, time: String) {
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(status, speed, time))
        }
    }

    private fun startStatsUpdates() {
        stopStatsUpdates()
        if (!settings.notifications) {
            updateNotification("Подключено", "—", "—")
            return
        }
        val started = connectedAt
        statsThread = Thread({
            var tick = 0
            while (xrayRunning) {
                val (up, down) = XrayEngine.stats()
                val bytesPerSecond = (up + down) / 2
                val seconds = ((System.currentTimeMillis() - started) / 1000L)
                    .coerceAtLeast(0L)
                val speed = formatSpeed(bytesPerSecond)
                val time = formatDuration(seconds)
                updateNotification("Подключено", speed, time)
                if (tick % 5 == 0) {
                    QberWidgetState.publish(
                        this,
                        WidgetSnapshot(
                            connected = true,
                            server = activeServer,
                            speed = speed,
                            time = time,
                        ),
                    )
                }
                tick++
                runCatching { Thread.sleep(2000) }
            }
        }, "qbernet-notification-stats").apply { start() }
    }

    private fun stopStatsUpdates() {
        statsThread?.interrupt()
        statsThread = null
    }

    private fun startByeDpiWatchdog() {
        stopByeDpiWatchdog()
        if (!VpnController.isByeDpi(this)) return
        watchdogThread = Thread({
            var restarts = 0
            while (xrayRunning) {
                runCatching { Thread.sleep(2000) }
                if (!xrayRunning) return@Thread
                if (ByeDpiEngine.isAlive()) continue
                if (restarts >= 3) {
                    val detail = ByeDpiEngine.lastOutput()
                    LogStore.add(
                        "ByeDPI не работает: $detail",
                        LogLevel.Error,
                        "byedpi",
                    )
                    VpnState.failed("ByeDPI остановился")
                    stopVpn()
                    return@Thread
                }
                restarts++
                LogStore.add(
                    "ByeDPI остановился, перезапуск ($restarts/3)",
                    LogLevel.Warn,
                    "byedpi",
                )
                val result = runBlocking { ByeDpiEngine.restart() }
                if (result.isFailure) {
                    LogStore.add(
                        "Перезапуск ByeDPI: ${result.exceptionOrNull()?.message}",
                        LogLevel.Error,
                        "byedpi",
                    )
                }
            }
        }, "qbernet-byedpi-watchdog").apply { start() }
    }

    private fun stopByeDpiWatchdog() {
        watchdogThread?.interrupt()
        watchdogThread = null
    }

    private fun reportXrayErrors() {
        val file = File(filesDir, "xray-error.log")
        if (!file.isFile) return
        val lines = runCatching {
            file.readLines()
                .filter {
                    it.contains("SOCKS", ignoreCase = true) ||
                        it.contains("general failure", ignoreCase = true)
                }
                .takeLast(3)
        }.getOrDefault(emptyList())
        if (lines.isNotEmpty()) {
            LogStore.add(
                "Xray: ${lines.joinToString(" | ").take(400)}",
                LogLevel.Warn,
                "xray",
            )
        }
    }

    private fun formatSpeed(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B/s"
        bytes < 1024 * 1024 -> String.format(
            java.util.Locale.US,
            "%.1f KB/s",
            bytes / 1024.0,
        )
        else -> String.format(
            java.util.Locale.US,
            "%.2f MB/s",
            bytes / (1024.0 * 1024.0),
        )
    }

    private fun formatDuration(seconds: Long): String {
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", minutes, secs)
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
}
