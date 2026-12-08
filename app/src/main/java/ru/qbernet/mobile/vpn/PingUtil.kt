package ru.qbernet.mobile.vpn

import android.util.Log
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * ICMP latency using the system `ping` binary.
 *
 * Android does not expose a raw ICMP socket to apps, but `/system/bin/ping` is
 * available on every supported release and runs as the calling app. If the
 * binary is unavailable or blocked, [InetAddress.isReachable] is used as a
 * fallback (ICMP or TCP echo, depending on the platform).
 */
object PingUtil {

    private const val TAG = "QberNetPing"
    private val timePattern = Regex("""time[=<]\s*([0-9]+(?:\.[0-9]+)?)\s*ms""")

    fun icmp(
        host: String,
        timeoutSeconds: Int = 2,
        fallbackTimeoutMs: Int = 1200,
    ): Int? {
        if (host.isBlank()) return null
        parseTime(runPing(host, timeoutSeconds))?.let { return it }
        return runCatching {
            val address = InetAddress.getByName(host)
            val started = System.nanoTime()
            if (!address.isReachable(fallbackTimeoutMs)) return null
            ((System.nanoTime() - started) / 1_000_000L)
                .toInt()
                .coerceIn(1, 9999)
        }.getOrNull()
    }

    /** Parses lines such as `64 bytes from 1.2.3.4: ... time=42.7 ms`. */
    fun parseTime(output: String?): Int? {
        if (output.isNullOrBlank()) return null
        val match = timePattern.find(output) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        return value.roundToInt().coerceIn(1, 9999)
    }

    private fun runPing(host: String, timeoutSeconds: Int): String? {
        val process = runCatching {
            ProcessBuilder(
                "/system/bin/ping",
                "-c", "1",
                "-n",
                "-W", timeoutSeconds.toString(),
                host,
            )
                .redirectErrorStream(true)
                .start()
        }.getOrNull() ?: return null

        return try {
            val finished = process.waitFor(
                (timeoutSeconds * 1000L) + 1500L,
                TimeUnit.MILLISECONDS,
            )
            if (!finished) {
                process.destroyForcibly()
                return null
            }
            process.inputStream.bufferedReader().use { it.readText() }
        } catch (error: Exception) {
            Log.w(TAG, "ping $host failed", error)
            null
        } finally {
            runCatching { process.destroy() }
        }
    }
}
