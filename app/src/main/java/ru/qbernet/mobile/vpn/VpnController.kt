package ru.qbernet.mobile.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import java.io.File

object VpnController {

    fun prepare(context: Context): Intent? = VpnService.prepare(context)

    fun hasPermission(context: Context): Boolean = VpnService.prepare(context) == null

    fun writeConfig(context: Context, config: String) {
        val target = File(context.filesDir, QberNetVpnService.CONFIG_FILE)
        val temp = File(context.filesDir, "${QberNetVpnService.CONFIG_FILE}.tmp")
        temp.writeText(config)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            target.writeText(config)
            temp.delete()
        }
    }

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
}
