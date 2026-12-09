package ru.qbernet.mobile.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.SubscriptionSource
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.KeyValueRow
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.StatusPill
import ru.qbernet.mobile.ui.components.formatMoney
import ru.qbernet.mobile.ui.components.initialOf
import ru.qbernet.mobile.ui.components.serverDisplayName
import ru.qbernet.mobile.ui.components.vpnStatusColor
import ru.qbernet.mobile.ui.components.vpnStatusLabel
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText
import ru.qbernet.mobile.vpn.VpnStatus

@Composable
fun MoreScreen(
    state: UiState,
    onOpenAccount: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenByeDpi: () -> Unit,
    onOpenSearch: () -> Unit,
    onCheckUpdates: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val plan = state.subscription?.plan ?: "QberNet"
    val name = state.userName.ifBlank { state.email.substringBefore('@').ifBlank { "QberNet" } }
    val server = state.servers.firstOrNull { it.id == state.selectedServerId }
    val activeSource = state.subscriptions.firstOrNull { it.id == state.activeSubscriptionId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "навигация",
            title = "Ещё",
            subtitle = "Инструменты, подписки и состояние сервиса.",
        )

        QCard {
            Row(
                modifier = Modifier.clickable(onClick = onOpenAccount),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .background(
                            Brush.linearGradient(listOf(QberPrimary, QberSecondary)),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        initialOf(name),
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, color = QberText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(state.email.ifBlank { "—" }, color = QberDim, fontSize = 9.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(plan, color = QberSecondary, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "· ${formatMoney(state.balance?.rubles ?: 0.0)}",
                            color = QberDim,
                            fontSize = 8.5.sp,
                        )
                    }
                }
                StatusPill(
                    text = if (state.vpnStatus == VpnStatus.Connected) "online" else "offline",
                    color = vpnStatusColor(state.vpnStatus),
                )
                Icon(Icons.Rounded.ChevronRight, null, tint = QberDim)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                "Инструменты",
                color = QberText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            MoreTile(
                icon = Icons.Rounded.Search,
                title = "Поиск и команды",
                subtitle = "Переходы, действия и серверы",
                onClick = onOpenSearch,
            )
            MoreTile(
                icon = Icons.Rounded.Layers,
                title = "Подписки",
                subtitle = if (activeSource != null) {
                    "Активна: ${activeSource.name}"
                } else {
                    "Источники и профили"
                },
                onClick = onOpenSubscriptions,
            )
            MoreTile(
                icon = Icons.Rounded.Insights,
                title = "Диагностика",
                subtitle = "IP, DNS, утечки и 5 проб пинга",
                onClick = onOpenDiagnostics,
            )
            MoreTile(
                icon = Icons.Rounded.LocalFireDepartment,
                title = "Обход DPI",
                subtitle = if (state.tunnelKind == ru.qbernet.mobile.data.TunnelKind.ByeDpi &&
                    state.vpnStatus == VpnStatus.Connected
                ) {
                    "ByeDPI включён"
                } else {
                    "ByeDPI · без VPN-сервера"
                },
                onClick = onOpenByeDpi,
            )
            MoreTile(
                icon = Icons.Rounded.Terminal,
                title = "Логи",
                subtitle = "Приложение, VPN и Xray-core",
                onClick = onOpenLogs,
            )
            MoreTile(
                icon = Icons.Rounded.Settings,
                title = "Настройки",
                subtitle = "DNS, TUN, split tunneling, эксперт-режим",
                onClick = onOpenSettings,
            )
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerifiedUser, null, tint = vpnStatusColor(state.vpnStatus))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "Сервис VPN",
                        color = QberText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(vpnStatusLabel(state.vpnStatus), vpnStatusColor(state.vpnStatus))
                }
                KeyValueRow("Сервер", server?.let { serverDisplayName(it.name) } ?: "не выбран")
                KeyValueRow("Протокол", server?.let { "${it.protocol} · ${it.network}" } ?: "—")
                KeyValueRow(
                    "Split tunneling",
                    when (state.settings.splitMode) {
                        ru.qbernet.mobile.data.SplitMode.Off -> "выключен"
                        ru.qbernet.mobile.data.SplitMode.Exclude -> "исключения (${state.settings.splitApps.size})"
                        ru.qbernet.mobile.data.SplitMode.Include -> "только выбранные (${state.settings.splitApps.size})"
                    },
                )
                KeyValueRow(
                    "Ядро",
                    "Xray-core 26.12 · MTU ${state.settings.mtu}",
                )
                KeyValueRow("Сессий в истории", state.sessions.size.toString())
                TextButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Memory, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Параметры туннеля", fontSize = 10.sp)
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    "О приложении",
                    color = QberText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                KeyValueRow("Версия", state.version)
                KeyValueRow("Репозиторий", "Qberrion/QberNet-Android")
                KeyValueRow("Активная подписка", activeSource?.name ?: "QberNet")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onCheckUpdates) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Проверить обновления", fontSize = 10.sp)
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/Qberrion/QberNet-Android"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }.onFailure {
                                Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("GitHub", fontSize = 10.sp)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(QberRed.copy(alpha = 0.08f), RoundedCornerShape(13.dp))
                .clickable(onClick = onLogout)
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Logout, null, tint = QberRed)
            Spacer(Modifier.width(8.dp))
            Text("Выйти из аккаунта", color = QberRed, fontSize = 12.sp)
        }

        Text(
            text = "QberNet Android · отдельный релизный цикл. " +
                "Windows-версия обновляется только при изменениях, затрагивающих обе платформы.",
            color = QberDim,
            fontSize = 9.sp,
            lineHeight = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MoreTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(QberPrimary.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = QberSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = QberText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = QberDim, fontSize = 8.5.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = QberDim, modifier = Modifier.size(17.dp))
    }
}
