package ru.qbernet.mobile.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.PingBars
import ru.qbernet.mobile.ui.components.flagEmoji
import ru.qbernet.mobile.ui.components.formatPing
import ru.qbernet.mobile.ui.components.rememberVpnPermissionAction
import ru.qbernet.mobile.ui.components.serverDisplayName
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText
import ru.qbernet.mobile.vpn.VpnStatus

private data class PaletteItem(
    val id: String,
    val group: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val accent: Color = QberSecondary,
    val action: () -> Unit,
)

@Composable
fun CommandPaletteScreen(
    state: UiState,
    onClose: () -> Unit,
    onNavigate: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSmartConnect: () -> Unit,
    onPrepareVpn: () -> Intent?,
    onRefresh: () -> Unit,
    onPingAll: () -> Unit,
    onCheckUpdates: () -> Unit,
    onLogout: () -> Unit,
    onSelectServer: (String) -> Unit,
) {
    val withVpn = rememberVpnPermissionAction(onPrepareVpn)
    var query by rememberSaveable { mutableStateOf("") }
    val connected = state.vpnStatus == VpnStatus.Connected

    val pages = listOf(
        PaletteItem("home", "Страницы", Icons.Rounded.Home, "Главная", "Обзор и подключение") {
            onNavigate("home")
        },
        PaletteItem("servers", "Страницы", Icons.Rounded.Dns, "Серверы", "Локации, пинг и избранное") {
            onNavigate("servers")
        },
        PaletteItem("subscriptions", "Страницы", Icons.Rounded.Layers, "Подписки", "Источники и профили") {
            onNavigate("subscriptions")
        },
        PaletteItem("account", "Страницы", Icons.Rounded.AccountBalanceWallet, "Аккаунт", "Баланс, тариф и платежи") {
            onNavigate("account")
        },
        PaletteItem("settings", "Страницы", Icons.Rounded.Settings, "Настройки", "DNS, TUN и split tunneling") {
            onNavigate("settings")
        },
        PaletteItem("diagnostics", "Страницы", Icons.Rounded.Insights, "Диагностика", "IP, DNS, утечки и пинг") {
            onNavigate("diagnostics")
        },
        PaletteItem("logs", "Страницы", Icons.Rounded.Terminal, "Логи", "Приложение, VPN и Xray-core") {
            onNavigate("logs")
        },
    )

    val actions = buildList {
        if (connected) {
            add(
                PaletteItem("disconnect", "Действия", Icons.Rounded.PowerSettingsNew, "Отключить VPN", "Завершить текущую сессию", QberRed) {
                    onDisconnect()
                    onClose()
                },
            )
        } else {
            add(
                PaletteItem("connect", "Действия", Icons.Rounded.PowerSettingsNew, "Подключить VPN", "Запустить TUN-туннель", QberGreen) {
                    withVpn {
                        onConnect()
                        onClose()
                    }
                },
            )
        }
        add(
            PaletteItem("smart", "Действия", Icons.Rounded.AutoAwesome, "Умное подключение", "Лучший сервер по пингу", QberSecondary) {
                withVpn {
                    onSmartConnect()
                    onClose()
                }
            },
        )
        add(
            PaletteItem("refresh", "Действия", Icons.Rounded.CloudDownload, "Обновить подписку", "Синхронизировать с кабинетом", QberSecondary) {
                onRefresh()
                onClose()
            },
        )
        add(
            PaletteItem("ping", "Действия", Icons.Rounded.Speed, "Пинговать все серверы", "ICMP / TCP по настройкам", QberSecondary) {
                onPingAll()
                onClose()
            },
        )
        add(
            PaletteItem("updates", "Действия", Icons.Rounded.Refresh, "Проверить обновления", "GitHub Releases", QberSecondary) {
                onCheckUpdates()
                onClose()
            },
        )
        add(
            PaletteItem("logout", "Действия", Icons.Rounded.Logout, "Выйти из аккаунта", "Завершить сессию QberNet", QberRed) {
                onLogout()
                onClose()
            },
        )
    }

    val servers = state.servers.map { server ->
        PaletteItem(
            id = "server-${server.id}",
            group = "Серверы",
            icon = Icons.Rounded.Public,
            title = serverDisplayName(server.name),
            subtitle = "${server.host}:${server.port} · ${formatPing(server.pingMs)}",
            accent = if (server.id == state.selectedServerId) QberGreen else QberSecondary,
        ) {
            onSelectServer(server.id)
            onNavigate("servers")
        }
    }

    val needle = query.trim().lowercase()
    val all = (pages + actions + servers).filter { item ->
        needle.isBlank() ||
            item.title.lowercase().contains(needle) ||
            item.subtitle.lowercase().contains(needle) ||
            item.group.lowercase().contains(needle)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", tint = QberDim)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "ПОИСК И КОМАНДЫ",
                    color = QberSecondary,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Text("QberNet", color = QberText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "как Ctrl+K",
                color = QberDim,
                fontSize = 8.5.sp,
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Страницы, действия или серверы…", fontSize = 12.sp) },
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

        if (all.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text("Ничего не найдено", color = QberDim, fontSize = 12.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val groups = all.groupBy { it.group }
                groups.forEach { (group, items) ->
                    item(key = "group-$group") {
                        Text(
                            group.uppercase(),
                            color = QberDim,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 3.dp),
                        )
                    }
                    items(items, key = { it.id }) { paletteItem ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    QberSurfaceHigh.copy(alpha = 0.42f),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    paletteItem.action()
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(
                                        paletteItem.accent.copy(alpha = 0.15f),
                                        RoundedCornerShape(9.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    paletteItem.icon,
                                    null,
                                    tint = paletteItem.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    paletteItem.title,
                                    color = QberText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    paletteItem.subtitle,
                                    color = QberDim,
                                    fontSize = 8.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (paletteItem.id.startsWith("server-")) {
                                val server = state.servers.firstOrNull { "server-${it.id}" == paletteItem.id }
                                if (server != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        PingBars(server.pingMs)
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            flagEmoji(server.name) ?: "",
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
