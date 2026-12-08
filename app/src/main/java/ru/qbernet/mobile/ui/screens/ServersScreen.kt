package ru.qbernet.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.ServerInfo
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.formatPing
import ru.qbernet.mobile.ui.theme.QberAmber
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@Composable
fun ServersScreen(
    servers: List<ServerInfo>,
    selectedServerId: String?,
    onSelect: (String) -> Unit,
    onRefreshPing: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = servers.filter {
        query.isBlank() ||
            it.name.contains(query, ignoreCase = true) ||
            it.host.contains(query, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(18.dp))
        ScreenHeader(
            eyebrow = "локации",
            title = "Серверы",
            subtitle = "Выберите локацию. Пинг — ICMP-отклик до сервера.",
            actions = {
                IconButton(onClick = onRefreshPing) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Пинг", tint = QberDim)
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Поиск по названию или хосту", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = QberDim) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = QberSecondary,
                unfocusedBorderColor = QberSurfaceHigh,
                focusedTextColor = QberText,
                unfocusedTextColor = QberText,
                cursorColor = QberSecondary,
            ),
        )
        Spacer(Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            QCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Dns, null, tint = QberDim, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (servers.isEmpty()) "Серверы не загружены" else "Ничего не найдено",
                        color = QberText,
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "Обновите подписку на главной.",
                        color = QberDim,
                        fontSize = 10.sp,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 18.dp),
            ) {
                items(filtered, key = { it.id }) { server ->
                    ServerRow(
                        server = server,
                        selected = server.id == selectedServerId,
                        onClick = { onSelect(server.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerRow(
    server: ServerInfo,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pingColor = when {
        server.pingMs == null -> QberDim
        server.pingMs < 120 -> QberGreen
        server.pingMs < 300 -> QberAmber
        else -> QberRed
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) QberPrimary.copy(alpha = 0.14f) else QberSurfaceHigh.copy(alpha = 0.55f),
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    if (selected) QberPrimary.copy(alpha = 0.25f)
                    else QberSurfaceHigh,
                    RoundedCornerShape(11.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Dns,
                contentDescription = null,
                tint = if (selected) QberSecondary else QberDim,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.size(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = server.name,
                color = QberText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = "${server.protocol} · ${server.network} · ${server.host}:${server.port}",
                color = QberDim,
                fontSize = 8.5.sp,
                maxLines = 1,
            )
        }
        Text(
            text = formatPing(server.pingMs),
            color = pingColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (selected) {
            Spacer(Modifier.size(7.dp))
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Выбран",
                tint = QberGreen,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
