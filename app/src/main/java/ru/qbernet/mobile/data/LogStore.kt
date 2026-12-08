package ru.qbernet.mobile.data

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LogStore {
    private const val MAX_LINES = 600
    private val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val ansi = Regex("\u001B\\[[;\\d]*[ -/]*[@-~]")
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines = _lines.asStateFlow()

    @Synchronized
    fun add(line: String) {
        if (line.isBlank()) return
        val clean = line.replace(ansi, "")
        Log.d("QberNet", clean)
        val stamped = "${formatter.format(Date())}  $clean"
        _lines.value = (_lines.value + stamped).takeLast(MAX_LINES)
    }

    @Synchronized
    fun clear() {
        _lines.value = emptyList()
    }

    fun export(): String = _lines.value.joinToString("\n")
}
