package ru.qbernet.mobile.data

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
    val id: Long,
    val time: String,
    val level: LogLevel,
    val scope: String,
    val message: String,
)

object LogStore {
    private const val MAX_LINES = 800
    private val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val ansi = Regex("\u001B\\[[;\\d]*[ -/]*[@-~]")
    private var nextId = 1L
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries = _entries.asStateFlow()
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines = _lines.asStateFlow()

    @Synchronized
    fun add(
        line: String,
        level: LogLevel = LogLevel.Info,
        scope: String = "app",
    ) {
        if (line.isBlank()) return
        val clean = line.replace(ansi, "").trim()
        Log.d("QberNet", clean)
        val entry = LogEntry(
            id = nextId++,
            time = formatter.format(Date()),
            level = level,
            scope = scope,
            message = clean,
        )
        val next = (_entries.value + entry).takeLast(MAX_LINES)
        _entries.value = next
        _lines.value = next.map { "${it.time}  ${it.message}" }
    }

    @Synchronized
    fun addCore(line: String) {
        val clean = line.replace(ansi, "").trim()
        if (clean.isBlank()) return
        val upper = clean.uppercase(Locale.US)
        val level = when {
            "ERROR" in upper || "FATAL" in upper || "PANIC" in upper -> LogLevel.Error
            "WARN" in upper -> LogLevel.Warn
            "DEBUG" in upper -> LogLevel.Debug
            else -> LogLevel.Info
        }
        add(clean, level, "core")
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        _lines.value = emptyList()
    }

    fun export(): String =
        _entries.value.joinToString("\n") { entry ->
            "${entry.time}  ${entry.level.name.uppercase(Locale.US)}  ${entry.scope}  ${entry.message}"
        }

    fun exportCore(): String =
        _entries.value
            .filter { it.scope == "core" }
            .joinToString("\n") { entry ->
                "${entry.time}  ${entry.level.name.uppercase(Locale.US)}  ${entry.message}"
            }
}
