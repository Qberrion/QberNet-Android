package ru.qbernet.mobile.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh

@Composable
fun LogsScreen() {
    val logs by LogStore.lines.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader(
            eyebrow = "диагностика",
            title = "Логи",
            subtitle = "sing-box, VPN и API. Хранятся только в памяти приложения.",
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

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(QberSurfaceHigh.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(18.dp),
            ) {
                Text(
                    "Логов пока нет. Подключите VPN или обновите подписку.",
                    color = QberDim,
                    fontSize = 11.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(QberSurfaceHigh.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 12.dp),
            ) {
                items(logs) { line ->
                    Text(
                        text = line,
                        color = when {
                            line.contains("Ошибка", ignoreCase = true) -> Color(0xFFFB7185)
                            line.contains("VPN подключён", ignoreCase = true) -> QberSecondary
                            else -> QberDim
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                }
            }
        }
    }
}
