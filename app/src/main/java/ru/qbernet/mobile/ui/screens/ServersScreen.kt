package ru.qbernet.mobile.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.ServerInfo
import ru.qbernet.mobile.data.PingMethod
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.EmptyState
import ru.qbernet.mobile.ui.components.FilterChip
import ru.qbernet.mobile.ui.components.MetricCard
import ru.qbernet.mobile.ui.components.PingBars
import ru.qbernet.mobile.ui.components.ProtocolBadge
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.flagEmoji
import ru.qbernet.mobile.ui.components.formatPing
import ru.qbernet.mobile.ui.components.rememberVpnPermissionAction
import ru.qbernet.mobile.ui.components.serverDisplayName
import ru.qbernet.mobile.ui.theme.QberAmber
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurface
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText
import ru.qbernet.mobile.vpn.VpnStatus

private enum class ServerSort(val label: String) {
    Default("По умолчанию"),
    Ping("По пингу"),
    Name("По имени"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    state: UiState,
    onSelect: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPingAll: () -> Unit,
    onSmartConnect: () -> Unit,
    onConnect: () -> Unit,
    onPrepareVpn: () -> Intent?,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var protocol by rememberSaveable { mutableStateOf("ALL") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(ServerSort.Default) }
    var details by remember { mutableStateOf<ServerInfo?>(null) }
    val withVpn = rememberVpnPermissionAction(onPrepareVpn)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val connected = state.vpnStatus == VpnStatus.Connected

    val filtered = remember(state.servers, query, protocol, favoritesOnly, sort, state.serversPinging) {
        val needle = query.trim().lowercase()
        val list = state.servers
            .filter { protocol == "ALL" || it.protocol.equals(protocol, ignoreCase = true) }
            .filter { !favoritesOnly || it.favorite }
            .filter {
                needle.isBlank() ||
                    it.name.lowercase().contains(needle) ||
                    it.host.lowercase().contains(needle) ||
                    it.protocol.lowercase().contains(needle)
            }
        when (sort) {
            ServerSort.Default -> list
            ServerSort.Name -> list.sortedBy { it.name.lowercase() }
            ServerSort.Ping -> if (state.serversPinging) {
                list
            } else {
                list.sortedBy { it.pingMs ?: Int.MAX_VALUE }
            }
        }
    }
    val pings = state.servers.mapNotNull { it.pingMs }
    val bestPing = pings.minOrNull()
    val avgPing = if (pings.isEmpty()) null else pings.average().toInt()
    val pingTotal = state.servers.size
    val pingDone = (pingTotal - state.pingingServerIds.size).coerceIn(0, pingTotal)
    val pingFraction = if (pingTotal == 0) 0f else pingDone.toFloat() / pingTotal

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(18.dp))
        ScreenHeader(
            eyebrow = "локации",
            title = "Серверы",
            subtitle = if (state.serversPinging) {
                "Проверяем серверы: $pingDone из $pingTotal"
            } else {
                "Выберите локацию. Пинг — ${pingMethodLabel(state.settings.pingMethod)}."
            },
            actions = {
                IconButton(onClick = onPingAll, enabled = !state.serversPinging) {
                    if (state.serversPinging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            color = QberSecondary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Пинг", tint = QberDim)
                    }
                }
            },
        )
        Spacer(Modifier.height(12.dp))

        if (state.serversPinging) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(QberSecondary.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = QberSecondary,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Пинг серверов",
                            color = QberText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "$pingDone / $pingTotal",
                            color = QberSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { pingFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = QberSecondary,
                        trackColor = QberSurfaceHigh,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard(
                icon = Icons.Rounded.Public,
                label = "Локаций",
                value = state.servers.size.toString(),
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                icon = Icons.Rounded.Speed,
                label = "Лучший пинг",
                value = formatPing(bestPing),
                accent = QberGreen,
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                icon = Icons.Rounded.Group,
                label = "Средний",
                value = formatPing(avgPing),
                accent = QberSecondary,
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                icon = Icons.Rounded.StarRate,
                label = "Избранное",
                value = state.favorites.size.toString(),
                accent = QberAmber,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Поиск по названию, протоколу или хосту", fontSize = 12.sp) },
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

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "ALL" to "Все",
                "VLESS" to "VLESS",
                "HYSTERIA2" to "Hysteria2",
                "VMESS" to "VMess",
                "TROJAN" to "Trojan",
                "TUIC" to "TUIC",
            ).forEach { (value, label) ->
                FilterChip(
                    text = label,
                    selected = protocol == value,
                    onClick = { protocol = value },
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                text = "★ Избранное",
                selected = favoritesOnly,
                onClick = { favoritesOnly = !favoritesOnly },
            )
            ServerSort.entries.forEach { option ->
                FilterChip(
                    text = option.label,
                    selected = sort == option,
                    onClick = { sort = option },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Метод: ${pingMethodLabel(state.settings.pingMethod)}",
            color = QberDim,
            fontSize = 8.5.sp,
            modifier = Modifier.padding(start = 2.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        QberPrimary.copy(alpha = 0.16f),
                        RoundedCornerShape(11.dp),
                    )
                    .clickable { withVpn(onSmartConnect) }
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = QberSecondary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Лучший сервер", color = QberText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                    .clickable(enabled = !state.serversPinging) { onPingAll() }
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.serversPinging) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = QberSecondary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Rounded.Refresh, null, tint = QberDim, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    if (state.serversPinging) "Пингуем $pingDone/$pingTotal" else "Пинговать все",
                    color = QberText,
                    fontSize = 10.sp,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                QCard {
                    EmptyState(
                        icon = Icons.Rounded.Dns,
                        title = if (favoritesOnly) "В избранном пусто" else "Ничего не найдено",
                        subtitle = if (favoritesOnly) {
                            "Отметьте серверы звездой, чтобы они были под рукой."
                        } else {
                            "Попробуйте другой запрос или сбросьте фильтр."
                        },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 18.dp),
            ) {
                items(filtered, key = { it.id }) { server ->
                    ServerRow(
                        server = server,
                        selected = server.id == state.selectedServerId,
                        connected = connected && server.id == state.selectedServerId,
                        pinging = server.id in state.pingingServerIds,
                        onClick = { onSelect(server.id) },
                        onFavorite = { onToggleFavorite(server.id) },
                        onDetails = { details = server },
                    )
                }
            }
        }
    }

    if (details != null) {
        val server = details!!
        ModalBottomSheet(
            onDismissRequest = { details = null },
            containerColor = QberSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val flag = flagEmoji(server.name)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(QberPrimary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = flag ?: server.name.firstOrNull()?.uppercase() ?: "?",
                            fontSize = if (flag != null) 23.sp else 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = QberText,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(serverDisplayName(server.name), color = QberText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${server.host}:${server.port}",
                            color = QberDim,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { details = null }) {
                        Icon(Icons.Rounded.Close, null, tint = QberDim)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProtocolBadge(server.protocol, server.network)
                    PingBars(server.pingMs)
                    Text(
                        formatPing(server.pingMs),
                        color = when {
                            server.pingMs == null -> QberDim
                            server.pingMs < 120 -> QberGreen
                            server.pingMs < 300 -> QberAmber
                            else -> QberRed
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                QCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailRow("Протокол", server.protocol)
                        DetailRow("Транспорт", server.network)
                        DetailRow("Хост", server.host)
                        DetailRow("Порт", server.port.toString())
                        DetailRow("Статус", if (server.id == state.selectedServerId) "выбран" else "не выбран")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString("${server.host}:${server.port}"))
                            Toast.makeText(context, "Хост скопирован", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Text("Копировать хост", fontSize = 11.sp)
                    }
                    TextButton(
                        onClick = {
                            onToggleFavorite(server.id)
                            details = details?.copy(favorite = !server.favorite)
                        },
                    ) {
                        Icon(
                            if (server.favorite) Icons.Rounded.StarRate else Icons.Rounded.StarBorder,
                            null,
                            tint = if (server.favorite) QberAmber else QberDim,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (server.favorite) "В избранном" else "В избранное", fontSize = 11.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(QberPrimary, RoundedCornerShape(12.dp))
                            .clickable {
                                onSelect(server.id)
                                details = null
                            }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = ColorWhite, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Выбрать", color = ColorWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(QberSurfaceHigh, RoundedCornerShape(12.dp))
                            .clickable {
                                onSelect(server.id)
                                details = null
                                withVpn(onConnect)
                            }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Подключиться", color = QberText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private val ColorWhite = androidx.compose.ui.graphics.Color.White

private fun pingMethodLabel(method: PingMethod): String = when (method) {
    PingMethod.Icmp -> "ICMP"
    PingMethod.Tcp -> "TCP"
    PingMethod.Proxy -> "через прокси"
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = QberDim, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Text(value, color = QberText, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ServerRow(
    server: ServerInfo,
    selected: Boolean,
    connected: Boolean,
    pinging: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onDetails: () -> Unit,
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
                if (selected) QberPrimary.copy(alpha = 0.14f) else QberSurfaceHigh.copy(alpha = 0.45f),
                RoundedCornerShape(15.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) QberPrimary.copy(alpha = 0.24f) else QberSurfaceHigh,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val flag = flagEmoji(server.name)
            Text(
                text = flag ?: server.name.firstOrNull()?.uppercase() ?: "?",
                fontSize = if (flag != null) 19.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) QberSecondary else QberText,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = serverDisplayName(server.name),
                    color = QberText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (server.recent) {
                    Spacer(Modifier.width(5.dp))
                    Text("недавно", color = QberSecondary, fontSize = 7.5.sp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProtocolBadge(server.protocol, server.network)
                Spacer(Modifier.width(6.dp))
                Text(
                    "${server.host}:${server.port}",
                    color = QberDim,
                    fontSize = 8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (pinging) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        color = QberSecondary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "пинг…",
                        color = QberSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PingBars(server.pingMs)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        formatPing(server.pingMs),
                        color = pingColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = when {
                    connected -> "активен"
                    selected -> "выбран"
                    else -> ""
                },
                color = if (connected) QberGreen else QberSecondary,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        IconButton(onClick = onFavorite, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = if (server.favorite) Icons.Rounded.StarRate else Icons.Rounded.StarBorder,
                contentDescription = "Избранное",
                tint = if (server.favorite) QberAmber else QberDim,
                modifier = Modifier.size(16.dp),
            )
        }
        IconButton(onClick = onDetails, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Info, contentDescription = "Подробнее", tint = QberDim, modifier = Modifier.size(15.dp))
        }
    }
}
