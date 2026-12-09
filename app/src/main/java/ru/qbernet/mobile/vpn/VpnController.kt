package ru.qbernet.mobile.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import java.io.File

enum class VpnEngine {
    SingBox,
    Xray,
}

object VpnController {

    fun prepare(context: Context): Intent? = VpnService.prepare(context)

    fun hasPermission(context: Context): Boolean = VpnService.prepare(context) == null

    fun writeConfig(
        context: Context,
        config: String,
        engine: VpnEngine = VpnEngine.SingBox,
        serverName: String = "",
        byeDpi: Boolean = false,
    ) {
        val target = File(context.filesDir, QberNetVpnService.CONFIG_FILE)
        val temp = File(context.filesDir, "${QberNetVpnService.CONFIG_FILE}.tmp")
        temp.writeText(config)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            target.writeText(config)
            temp.delete()
        }
        context.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENGINE, engine.name)
            .putString(KEY_SERVER_NAME, serverName)
            .putBoolean(KEY_BYEDPI, byeDpi)
            .apply()
    }

    fun isByeDpi(context: Context): Boolean =
        context.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_BYEDPI, false)

    fun clearByeDpi(context: Context) {
        context.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BYEDPI, false)
            .apply()
    }

    fun serverName(context: Context): String =
        context.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SERVER_NAME, "VPN")
            .orEmpty()
            .ifBlank { "VPN" }

    fun engine(context: Context): VpnEngine =
        runCatching {
            VpnEngine.valueOf(
                context.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_ENGINE, VpnEngine.SingBox.name)
                    ?: VpnEngine.SingBox.name,
            )
        }.getOrDefault(VpnEngine.SingBox)

    fun hasConfig(context: Context): Boolean =
        File(context.filesDir, QberNetVpnService.CONFIG_FILE).isFile

    fun start(context: Context) {
        val intent = Intent(context, QberNetVpnService::class.java)
            .setAction(QberNetVpnService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, QberNetVpnService::class.java)
            .setAction(QberNetVpnService.ACTION_STOP)
        runCatching { context.startService(intent) }
    }

    private const val ENGINE_PREFS = "qbernet_vpn_engine"
    private const val KEY_ENGINE = "engine"
    private const val KEY_SERVER_NAME = "server_name"
    private const val KEY_BYEDPI = "byedpi"
}
