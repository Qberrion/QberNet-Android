package ru.qbernet.mobile.vpn

import android.content.Context
import io.nekohasekai.libbox.BoxService
import io.nekohasekai.libbox.Libbox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.data.ProxyPingConfig
import ru.qbernet.mobile.data.ServerInfo
import ru.qbernet.mobile.data.SubscriptionParser
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Latency through the actual proxy server.
 *
 * One short-lived sing-box core is started with the full subscription outbounds,
 * a local mixed inbound and a Clash API. For each server the selector is switched
 * through the Clash API and a SOCKS5 CONNECT is measured through the mixed inbound.
 * This matches the desktop "ping via proxy" behaviour without starting one core
 * per server (which was too memory-hungry on Android).
 */
class ProxyPinger(private val context: Context) {

    private data class CoreSession(
        val apiPort: Int,
        val mixedPort: Int,
        val selectorTag: String,
    )

    private val mutex = Mutex()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()
    private val readyClient = apiClient.newBuilder()
        .readTimeout(1, TimeUnit.SECONDS)
        .build()

    private var service: BoxService? = null
    private var platform: PingPlatformInterface? = null

    suspend fun pingAll(
        rawConfig: String,
        servers: List<ServerInfo>,
        onResult: ((String, Int?) -> Unit)? = null,
    ): Map<String, Int?> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val core = startCore(rawConfig)
                ?: return@withContext servers.associate { it.id to null }
            try {
                val result = LinkedHashMap<String, Int?>()
                servers.forEachIndexed { index, server ->
                    val selected = index == 0 ||
                        select(core.apiPort, core.selectorTag, server.id)
                    val value = if (selected) {
                        socks5Probe(
                            core.mixedPort,
                            TARGET_HOST,
                            TARGET_PORT,
                            PROBE_TIMEOUT_MS,
                        )
                    } else {
                        null
                    }
                    result[server.id] = value
                    onResult?.invoke(server.id, value)
                }
                result
            } finally {
                closeCore()
            }
        }
    }

    suspend fun pingSamples(
        rawConfig: String,
        server: ServerInfo,
        count: Int = 5,
    ): List<Int?> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val core = startCore(rawConfig)
                ?: return@withContext List(count) { null }
            try {
                if (!select(core.apiPort, core.selectorTag, server.id)) {
                    return@withContext List(count) { null }
                }
                val result = mutableListOf<Int?>()
                repeat(count) { index ->
                    result.add(
                        socks5Probe(
                            core.mixedPort,
                            TARGET_HOST,
                            TARGET_PORT,
                            PROBE_TIMEOUT_MS,
                        ),
                    )
                    if (index < count - 1) delay(150)
                }
                result
            } finally {
                closeCore()
            }
        }
    }

    private suspend fun startCore(rawConfig: String): CoreSession? {
        for (dnsAddress in listOf("local", "1.1.1.1")) {
            val apiPort = freePort() ?: continue
            var mixedPort = freePort() ?: continue
            if (mixedPort == apiPort) {
                mixedPort = freePort() ?: continue
            }
            val config: ProxyPingConfig = SubscriptionParser.buildProxyPingSelectConfig(
                rawConfig,
                apiPort,
                mixedPort,
                dnsAddress,
            ) ?: continue
            val pingPlatform = PingPlatformInterface(context)
            val pingService = runCatching {
                Libbox.newService(config.json, pingPlatform)
            }.getOrNull()
            if (pingService == null) {
                pingPlatform.closeMonitor()
                continue
            }
            try {
                pingService.start()
                if (awaitClashApi(apiPort) && awaitMixedPort(mixedPort)) {
                    service = pingService
                    platform = pingPlatform
                    return CoreSession(apiPort, mixedPort, config.selectorTag)
                }
            } catch (error: Exception) {
                LogStore.add(
                    "Proxy ping core: ${error.message}",
                    LogLevel.Debug,
                    "ping",
                )
            }
            runCatching { pingService.close() }
            pingPlatform.closeMonitor()
        }
        LogStore.add(
            "Proxy ping: не удалось запустить временное ядро",
            LogLevel.Debug,
            "ping",
        )
        return null
    }

    private suspend fun awaitClashApi(port: Int): Boolean {
        val url = HttpUrl.Builder()
            .scheme("http")
            .host("127.0.0.1")
            .port(port)
            .addPathSegment("proxies")
            .build()
        val deadline = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < deadline) {
            val ready = runCatching {
                readyClient.newCall(
                    Request.Builder().url(url).get().build(),
                ).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (ready) return true
            delay(60)
        }
        return false
    }

    private suspend fun awaitMixedPort(port: Int): Boolean {
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline) {
            val ready = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", port), 150)
                }
                true
            }.getOrDefault(false)
            if (ready) return true
            delay(60)
        }
        return false
    }

    private fun select(apiPort: Int, selectorTag: String, serverId: String): Boolean =
        runCatching {
            val url = HttpUrl.Builder()
                .scheme("http")
                .host("127.0.0.1")
                .port(apiPort)
                .addPathSegment("proxies")
                .addPathSegment(selectorTag)
                .build()
            val body = "{\"name\":${JSONObject.quote(serverId)}}"
                .toRequestBody(jsonMediaType)
            apiClient.newCall(
                Request.Builder().url(url).put(body).build(),
            ).execute().use { response ->
                if (!response.isSuccessful) {
                    LogStore.add(
                        "Proxy select $serverId: HTTP ${response.code}",
                        LogLevel.Debug,
                        "ping",
                    )
                }
                response.isSuccessful
            }
        }.getOrElse { error ->
            LogStore.add(
                "Proxy select $serverId: ${error.message}",
                LogLevel.Debug,
                "ping",
            )
            false
        }

    private fun socks5Probe(
        localPort: Int,
        host: String,
        port: Int,
        timeoutMs: Int,
    ): Int? {
        val socket = Socket()
        return try {
            socket.connect(InetSocketAddress("127.0.0.1", localPort), 3000)
            socket.soTimeout = timeoutMs
            val output = socket.getOutputStream()
            val input = socket.getInputStream()

            output.write(byteArrayOf(0x05, 0x01, 0x00))
            output.flush()
            val greeting = ByteArray(2)
            input.readFully(greeting)
            if ((greeting[0].toInt() and 0xFF) != 0x05 ||
                (greeting[1].toInt() and 0xFF) != 0x00
            ) {
                return null
            }

            val hostBytes = host.toByteArray(Charsets.UTF_8)
            val request = java.io.ByteArrayOutputStream()
            request.write(0x05)
            request.write(0x01)
            request.write(0x00)
            request.write(0x03)
            request.write(hostBytes.size)
            request.write(hostBytes)
            request.write((port shr 8) and 0xFF)
            request.write(port and 0xFF)

            val started = System.nanoTime()
            output.write(request.toByteArray())
            output.flush()

            val header = ByteArray(4)
            input.readFully(header)
            if ((header[0].toInt() and 0xFF) != 0x05 ||
                (header[1].toInt() and 0xFF) != 0x00
            ) {
                return null
            }
            when (header[3].toInt() and 0xFF) {
                0x01 -> input.readFully(ByteArray(6))
                0x04 -> input.readFully(ByteArray(18))
                0x03 -> {
                    val length = input.read()
                    if (length < 0) return null
                    input.readFully(ByteArray(length + 2))
                }
                else -> return null
            }
            val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).toInt()
            elapsedMs.coerceIn(1, 9999)
        } catch (error: Exception) {
            null
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun InputStream.readFully(buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = read(buffer, offset, buffer.size - offset)
            if (read < 0) throw IOException("Unexpected end of stream")
            offset += read
        }
    }

    private fun closeCore() {
        runCatching { service?.close() }
        service = null
        platform?.closeMonitor()
        platform = null
    }

    private fun freePort(): Int? = runCatching {
        ServerSocket(0).use { it.localPort }
    }.getOrNull()

    private companion object {
        const val TARGET_HOST = "cp.cloudflare.com"
        const val TARGET_PORT = 443
        const val PROBE_TIMEOUT_MS = 4000
    }
}
