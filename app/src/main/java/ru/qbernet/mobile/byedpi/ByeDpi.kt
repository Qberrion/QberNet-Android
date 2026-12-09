package ru.qbernet.mobile.byedpi

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.LogStore
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

data class ByeDpiPreset(
    val id: String,
    val title: String,
    val description: String,
    val args: String,
)

object ByeDpiPresets {

    val all: List<ByeDpiPreset> = listOf(
        ByeDpiPreset(
            "auto",
            "Авто (рекомендуется)",
            "Disorder + разрыв SNI + TLS-запись. Универсальная стратегия.",
            "-d1 -s1+s -r1+s -An",
        ),
        ByeDpiPreset(
            "oob",
            "OOB",
            "Внеполосный байт в SNI. Может рвать TLS к видеосерверам — для YouTube лучше «Авто».",
            "-o1+s -e97 -An",
        ),
        ByeDpiPreset(
            "fake",
            "Fake TLS",
            "Поддельный ClientHello с TTL 8 и чужим SNI.",
            "-f-1 -t8 -n www.iana.org -Qr -An",
        ),
        ByeDpiPreset(
            "disorder",
            "Disorder",
            "Меняет порядок пакетов ClientHello. Быстрый и мягкий вариант.",
            "-d1 -An",
        ),
        ByeDpiPreset(
            "split",
            "Split SNI",
            "Делит TLS ClientHello внутри SNI.",
            "-s1+s -An",
        ),
        ByeDpiPreset(
            "tlsrec",
            "TLS record",
            "Разбивает TLS ClientHello на отдельные записи.",
            "-r1+s -An",
        ),
        ByeDpiPreset(
            "mix",
            "Микс",
            "OOB + disorder + fake. Для сложных блокировок.",
            "-o2 -d2:5:2+h -o50+s -f-4 -r2+s -An",
        ),
        ByeDpiPreset(
            "aggressive",
            "Агрессивная",
            "Многоступенчатая стратегия из свежих наборов ByeDPI.",
            "-s3:5:2+sm -f-200 -Qr -a1 -At,r,s,c -d1 -s4+sm -s8+sm " +
                "-d10:3:4+sm -a1 -At,r,s,c -o2 -f-30 -At,r,s,c -Mh -r6+s " +
                "-s2:7:2+sm -s16:6:3+sm -f-250 -a1 -At,r,s,c -s3+sm -s6+sm " +
                "-s7+sm -q30+sm -a1 -An",
        ),
        ByeDpiPreset(
            "custom",
            "Свои аргументы",
            "Полный контроль над параметрами ciadpi.",
            "",
        ),
    )

    fun byId(id: String): ByeDpiPreset = all.firstOrNull { it.id == id } ?: all.first()

    fun argsFor(settings: AppSettings): List<String> {
        val preset = byId(settings.byeDpiPreset)
        return if (preset.id == "custom") {
            tokenize(settings.byeDpiCustomArgs)
        } else {
            tokenize(preset.args)
        }
    }

    fun tokenize(input: String): List<String> {
        if (input.isBlank()) return emptyList()
        val pattern = Regex("\"([^\"]*)\"|'([^']*)'|(\\S+)")
        return pattern.findAll(input).map { match ->
            match.groups[1]?.value ?: match.groups[2]?.value ?: match.groupValues[3]
        }.toList()
    }
}

object ByeDpiEngine {

    @Volatile
    var port: Int = 0
        private set

    @Volatile
    var running: Boolean = false
        private set

    private var process: Process? = null
    private var lastCommand: List<String> = emptyList()
    private val lastLines = ArrayDeque<String>()

    @Volatile
    private var lastExitCode: Int? = null

    fun isAlive(): Boolean = process?.isAlive == true

    fun lastOutput(): String = synchronized(lastLines) {
        lastLines.joinToString(" | ").take(300)
    }

    fun reservePort(): Int = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use {
        it.localPort
    }

    suspend fun start(
        context: Context,
        tcpPort: Int,
        settings: AppSettings,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        stop()
        val binary = File(context.applicationInfo.nativeLibraryDir, "libciadpi.so")
        if (!binary.isFile) {
            return@withContext Result.failure(
                IllegalStateException("Не найден движок ByeDPI для этой архитектуры"),
            )
        }
        if (!binary.canExecute()) runCatching { binary.setExecutable(true) }

        val args = buildList {
            add(binary.absolutePath)
            add("-i127.0.0.1")
            add("-p$tcpPort")
            add("-c512")
            val domains = lines(settings.byeDpiDomains)
            if (domains.isNotEmpty()) add("-H:${domains.joinToString(" ")}")
            val ips = lines(settings.byeDpiIps)
            if (ips.isNotEmpty()) add("-j:${ips.joinToString(" ")}")
            addAll(ByeDpiPresets.argsFor(settings))
        }
        lastCommand = args
        launch(args, tcpPort)
    }

    suspend fun restart(): Result<Unit> = withContext(Dispatchers.IO) {
        val command = lastCommand
        if (command.isEmpty() || port <= 0) {
            return@withContext Result.failure(
                IllegalStateException("Нет параметров для перезапуска ByeDPI"),
            )
        }
        launch(command, port)
    }

    private suspend fun launch(
        args: List<String>,
        tcpPort: Int,
    ): Result<Unit> {
        try {
            lastLines.clear()
            lastExitCode = null
            val started = ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
            process = started
            Thread({
                runCatching {
                    started.inputStream.bufferedReader().forEachLine { line ->
                        synchronized(lastLines) {
                            lastLines.addLast(line)
                            while (lastLines.size > 12) lastLines.removeFirst()
                        }
                        Log.d("QberNetByeDpi", line)
                    }
                }
                lastExitCode = runCatching { started.exitValue() }.getOrNull()
                if (!started.isAlive) running = false
            }, "qbernet-byedpi-log").start()

            val deadline = System.currentTimeMillis() + 6_000
            while (System.currentTimeMillis() < deadline) {
                if (!started.isAlive) {
                    val message = lastError(started.exitValue())
                    stop()
                    return Result.failure(IllegalStateException(message))
                }
                if (canConnect(tcpPort)) {
                    port = tcpPort
                    running = true
                    LogStore.add(
                        "ByeDPI запущен на 127.0.0.1:$tcpPort",
                        LogLevel.Info,
                        "byedpi",
                    )
                    return Result.success(Unit)
                }
                delay(120)
            }
            stop()
            return Result.failure(
                IllegalStateException("ByeDPI не открыл локальный порт $tcpPort"),
            )
        } catch (error: Exception) {
            Log.d("QberNetByeDpi", "start failed", error)
            stop()
            return Result.failure(error)
        }
    }

    fun stop() {
        val current = process
        process = null
        running = false
        port = 0
        lastCommand = emptyList()
        if (current != null) {
            runCatching { current.destroy() }
            runCatching {
                if (!current.waitFor(700, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    current.destroyForcibly()
                }
            }
            LogStore.add("ByeDPI остановлен", LogLevel.Info, "byedpi")
        }
    }

    private fun canConnect(port: Int): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress("127.0.0.1", port), 250)
        }
    }.isSuccess

    private fun lastError(exitCode: Int): String {
        val detail = synchronized(lastLines) { lastLines.joinToString(" ").take(180) }
        return if (detail.isBlank()) {
            "ByeDPI завершился с кодом $exitCode"
        } else {
            "ByeDPI: $detail"
        }
    }

    private fun lines(value: String): List<String> =
        value.split('\n', '\r', ',', ' ')
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
}

object ByeDpiChecks {
    data class Service(val title: String, val url: String)

    val services = listOf(
        Service("YouTube", "https://www.youtube.com/generate_204"),
        Service("Discord", "https://discord.com/api/v9/gateway"),
        Service("Google", "https://www.google.com/generate_204"),
    )

    fun initial(): List<ru.qbernet.mobile.data.ByeDpiCheck> =
        services.map { ru.qbernet.mobile.data.ByeDpiCheck(it.title) }
}
