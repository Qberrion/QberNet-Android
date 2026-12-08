package ru.qbernet.mobile.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.data.SessionStore

/**
 * Starts the VPN after a device reboot when both "autostart" and
 * "autoConnect" are enabled in QberNet settings.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        val settings = SessionStore(context).loadSettings()
        if (!settings.autostart || !settings.autoConnect) return
        if (!VpnController.hasConfig(context)) return
        if (!VpnController.hasPermission(context)) {
            LogStore.add(
                "Автозапуск: разрешение VPN не выдано",
                LogLevel.Warn,
                "vpn",
            )
            return
        }
        runCatching { VpnController.start(context) }
            .onSuccess {
                LogStore.add("Автозапуск VPN после загрузки", LogLevel.Info, "vpn")
            }
            .onFailure {
                LogStore.add(
                    "Автозапуск VPN не удался: ${it.message}",
                    LogLevel.Warn,
                    "vpn",
                )
            }
    }
}
