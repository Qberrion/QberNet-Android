package ru.qbernet.xray

import android.content.Context
import android.net.VpnService
import android.util.Log
import androidx.core.content.ContextCompat
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File
import java.io.FileOutputStream

enum class XrayStatus { Stopped, Starting, Connected, Error }

object XrayState {
    val status = kotlinx.coroutines.flow.MutableStateFlow(XrayStatus.Stopped)
    val error = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val traffic = kotlinx.coroutines.flow.MutableStateFlow(0L to 0L)
}

object XrayEngine {

    private var controller: CoreController? = null
    private var initialized = false

    fun version(): String = runCatching { Libv2ray.checkVersionX() }.getOrDefault("?")

    @Synchronized
    fun start(context: Context, config: String, tunFd: Int): String? {
        stop()
        return try {
            init(context)
            val core = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun startup(): Long = 0
                override fun shutdown(): Long = 0
                override fun onEmitStatus(status: Long, msg: String?): Long = 0
            })
            core.startLoop(config, tunFd)
            if (!core.isRunning) {
                runCatching { core.stopLoop() }
                return "Xray core did not start"
            }
            controller = core
            null
        } catch (error: Exception) {
            Log.e("QberNetXray", "start failed: ${error.message}", error)
            runCatching { controller?.stopLoop() }
            controller = null
            error.message ?: error.toString()
        }
    }

    @Synchronized
    fun stop() {
        runCatching { controller?.stopLoop() }
        controller = null
    }

    fun stats(): Pair<Long, Long> {
        val core = controller ?: return 0L to 0L
        return runCatching {
            val raw = core.queryAllOutboundTrafficStats()
            parseStats(raw)
        }.getOrDefault(0L to 0L)
    }

    private fun parseStats(raw: String?): Pair<Long, Long> {
        if (raw.isNullOrBlank()) return 0L to 0L
        var up = 0L
        var down = 0L
        raw.split(';').forEach { item ->
            val parts = item.split(',')
            if (parts.size == 3) {
                val value = parts[2].toLongOrNull() ?: 0L
                when (parts[1].trim().lowercase()) {
                    "uplink" -> up += value
                    "downlink" -> down += value
                }
            }
        }
        return up to down
    }

    private fun init(context: Context) {
        if (initialized) return
        Seq.setContext(context.applicationContext)
        val dir = context.getDir("xray", Context.MODE_PRIVATE)
        listOf("geoip.dat", "geosite.dat").forEach { name ->
            val target = File(dir, name)
            if (!target.exists() || target.length() < 1024) {
                runCatching {
                    context.assets.open(name).use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                }
            }
        }
        Libv2ray.touch()
        Libv2ray.initCoreEnv(dir.absolutePath, "")
        initialized = true
    }
}

object VpnController {

    fun prepare(context: Context): android.content.Intent? = VpnService.prepare(context)

    fun hasPermission(context: Context): Boolean = VpnService.prepare(context) == null

    fun start(context: Context) {
        val intent = android.content.Intent(context, XrayVpnService::class.java)
            .setAction(XrayVpnService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = android.content.Intent(context, XrayVpnService::class.java)
            .setAction(XrayVpnService.ACTION_STOP)
        runCatching { context.startService(intent) }
    }
}
