package ru.qbernet.mobile.xray

import android.content.Context
import android.util.Log
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.LogStore
import java.io.File
import java.io.FileOutputStream

/**
 * Thin wrapper around AndroidLibXrayLite. The VpnService owns the TUN fd and
 * passes it to startLoop; Xray's TUN inbound consumes raw packets from it.
 */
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
            LogStore.add("Xray-core запущен", LogLevel.Info, "xray")
            null
        } catch (error: Exception) {
            Log.e("QberNetXray", "start failed: ${error.message}", error)
            LogStore.add(
                "Xray ошибка: ${error.message}",
                LogLevel.Error,
                "xray",
            )
            runCatching { controller?.stopLoop() }
            controller = null
            error.message ?: error.toString()
        }
    }

    @Synchronized
    fun stop() {
        if (controller != null) {
            runCatching { controller?.stopLoop() }
            controller = null
            LogStore.add("Xray-core остановлен", LogLevel.Info, "xray")
        }
    }

    fun stats(): Pair<Long, Long> {
        val core = controller ?: return 0L to 0L
        return runCatching { parseStats(core.queryAllOutboundTrafficStats()) }
            .getOrDefault(0L to 0L)
    }

    /**
     * Measures latency to [url] through a one-off Xray config. Used by the
     * "ping via proxy" mode without starting a long-lived second core.
     */
    fun measure(context: Context, config: String, url: String): Int? {
        init(context)
        return runCatching {
            Libv2ray.measureOutboundDelay(config, url)
        }.getOrNull()?.takeIf { it in 1..30_000 }?.toInt()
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

    @Synchronized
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
