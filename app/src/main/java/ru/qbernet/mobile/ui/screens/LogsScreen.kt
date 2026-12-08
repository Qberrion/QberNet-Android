package ru.qbernet.mobile.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.qbernet.mobile.data.LogEntry
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.ui.components.EmptyState
import ru.qbernet.mobile.ui.components.FilterChip
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.theme.QberAmber
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@Composable
fun LogsScreen() {
    val entries by LogStore.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    var coreTab by rememberSaveable { mutableStateOf(false) }
    var autoScroll by rememberSaveable { mutableStateOf(true) }
    val enabled = remember {
        mutableStateOf(
            mapOf(
                LogLevel.Debug to true,
                LogLevel.Info to true,
                LogLevel.Warn to true,
                LogLevel.Error to true,
            ),
        )
    }

    val tabEntries = entries.filter { if (coreTab) it.scope == "core" else it.scope != "core" }
    val counts = LogLevel.entries.associateWith { level -> tabEntries.count { it.level == level } }
    val needle = query.trim().lowercase()
    val visible = tabEntries.filter { entry ->
        enabled.value[entry.level] == true &&
            (
                needle.isBlank() ||
                    entry.message.lowercase().contains(needle) ||
                    entry.scope.lowercase().contains(needle)
                )
    }

    LaunchedEffect(visible.size, autoScroll, coreTab) {
        if (autoScroll && visible.isNotEmpty()) {
            listState.animateScrollToItem(visible.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenHeader(
            eyebrow = "диагностика",
            title = "Логи",
            subtitle = "События приложения, VPN и Xray-core. Без паролей и токенов.",
            actions = {
                IconButton(
                    onClick = {
                        val text = LogStore.export().ifBlank { "QberNet: логов пока нет" }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "QberNet logs")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(intent, "Поделиться логами")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Поделиться", tint = QberDim)
                }
                IconButton(onClick = { LogStore.clear() }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Очистить", tint = QberDim)
                }
            },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                text = "Приложение",
                selected = !coreTab,
                onClick = { coreTab = false },
            )
            FilterChip(
                text = "Ядро / VPN",
                selected = coreTab,
                onClick = { coreTab = true },
            )
            Spacer(Modifier.weight(1f))
            FilterChip(
                text = if (autoScroll) "Автоскролл" else "Без автоскролла",
                selected = autoScroll,
                onClick = { autoScroll = !autoScroll },
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Поиск по сообщению или тегу", fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = QberDim) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = QberSecondary,
                unfocusedBorderColor = QberSurfaceHigh,
                focusedTextColor = QberText,
                unfocusedTextColor = QberText,
                cursorColor = QberSecondary,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            LogLevel.entries.forEach { level ->
                val active = enabled.value[level] == true
                FilterChip(
                    text = "${level.name.uppercase()} ${counts[level] ?: 0}",
                    selected = active,
                    onClick = {
                        enabled.value = enabled.value.toMutableMap().apply {
                            this[level] = !active
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (visible.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                QCard {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = "Нет событий для показа",
                        subtitle = "Измените фильтры уровней, очистите поиск или подключите VPN.",
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 12.dp),
            ) {
                items(visible, key = { it.id }) { entry ->
                    LogLine(entry)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "обновление в реальном времени",
                color = QberDim,
                fontSize = 8.sp,
            )
            Text(
                "показано ${visible.size} из ${entries.size}",
                color = QberDim,
                fontSize = 8.sp,
            )
        }
    }
}

@Composable
private fun LogLine(entry: LogEntry) {
    val color = when (entry.level) {
        LogLevel.Debug -> QberDim
        LogLevel.Info -> QberSecondary
        LogLevel.Warn -> QberAmber
        LogLevel.Error -> QberRed
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (entry.level == LogLevel.Error) {
                    QberRed.copy(alpha = 0.07f)
                } else {
                    QberSurfaceHigh.copy(alpha = 0.25f)
                },
                RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = entry.time,
            color = QberDim,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(54.dp),
        )
        Text(
            text = entry.level.name.take(1).uppercase(),
            color = color,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(12.dp),
        )
        Text(
            text = entry.scope.uppercase(),
            color = QberPrimary,
            fontSize = 7.5.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(38.dp),
        )
        Text(
            text = entry.message,
            color = QberText,
            fontSize = 8.5.sp,
            lineHeight = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
    }
}
