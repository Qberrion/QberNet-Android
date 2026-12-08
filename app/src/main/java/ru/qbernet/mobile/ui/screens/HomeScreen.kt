package ru.qbernet.mobile.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.Dot
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.StatPill
import ru.qbernet.mobile.ui.components.formatPing
import ru.qbernet.mobile.ui.components.formatTraffic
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
fun HomeScreen(
    state: UiState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onPrepareVpn: () -> android.content.Intent?,
    onOpenServers: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenLogs: () -> Unit,
) {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) onConnect()
    }
    val selected = state.servers.firstOrNull { it.id == state.selectedServerId }
        ?: state.servers.firstOrNull()
    val connected = state.vpnStatus == VpnStatus.Connected
    val busy = state.vpnStatus == VpnStatus.Starting
    val statusColor by animateColorAsState(
        targetValue = vpnStatusColor(state.vpnStatus),
        label = "vpn-status",
    )

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader(
            eyebrow = "QberNet · private network",
            title = "Обзор",
            subtitle = "Один аккаунт — VPN на Windows и Android.",
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = QberDim)
                }
            },
        )

        QCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(statusColor, 9)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = vpnStatusLabel(state.vpnStatus),
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (busy) {
                        Spacer(Modifier.size(8.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = QberSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .size(176.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (connected) {
                                    listOf(
                                        QberGreen.copy(alpha = 0.34f),
                                        QberGreen.copy(alpha = 0.06f),
                                        Color.Transparent,
                                    )
                                } else {
                                    listOf(
                                        QberPrimary.copy(alpha = 0.42f),
                                        QberPrimary.copy(alpha = 0.08f),
                                        Color.Transparent,
                                    )
                                },
                            ),
                        )
                        .border(
                            1.dp,
                            if (connected) QberGreen.copy(alpha = 0.55f)
                            else QberPrimary.copy(alpha = 0.45f),
                            CircleShape,
                        )
                        .clickable(enabled = !busy) {
                            if (connected) {
                                onDisconnect()
                            } else {
                                val intent = onPrepareVpn()
                                if (intent != null) launcher.launch(intent) else onConnect()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (connected) QberGreen else QberText,
                            modifier = Modifier.size(42.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (connected) "ОТКЛЮЧИТЬ" else "ПОДКЛЮЧИТЬ",
                            color = if (connected) QberGreen else QberText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (selected == null) "Сервер не выбран" else selected.name,
                    color = QberText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = selected?.let {
                        "${it.protocol} · ${it.network} · ${formatPing(it.pingMs)}"
                    } ?: "Обновите подписку",
                    color = QberDim,
                    fontSize = 10.sp,
                )

                if (state.vpnStatus == VpnStatus.Error && !state.vpnError.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.vpnError,
                        color = QberRed,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
        }

        val subscription = state.subscription
        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Подписка",
                        color = QberText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = when {
                            subscription == null -> "нет данных"
                            subscription.isActive -> "активна"
                            else -> subscription.status
                        },
                        color = if (subscription?.isActive == true) QberGreen else QberRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatPill(
                        label = "Осталось",
                        value = subscription?.let {
                            if (it.daysLeft > 9999) "∞" else "${it.daysLeft} дн."
                        } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    StatPill(
                        label = "Трафик",
                        value = subscription?.let {
                            formatTraffic(it.trafficUsedGb, it.trafficLimitGb)
                        } ?: "—",
                        accent = QberSecondary,
                        modifier = Modifier.weight(1.3f),
                    )
                    StatPill(
                        label = "Устройства",
                        value = subscription?.deviceLimit?.takeIf { it > 0 }?.toString() ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
                if (subscription != null) {
                    val fraction = if (subscription.trafficLimitGb > 0) {
                        (subscription.trafficUsedGb / subscription.trafficLimitGb)
                            .coerceIn(0.0, 1.0)
                            .toFloat()
                    } else {
                        0f
                    }
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(QberSurfaceHigh),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(QberSecondary, QberPrimary),
                                        ),
                                    ),
                            )
                        }
                    }
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Быстрые действия",
                    color = QberText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                QuickAction(
                    icon = Icons.Rounded.Dns,
                    title = "Серверы",
                    subtitle = "${state.servers.size} локаций · выбрать и проверить пинг",
                    onClick = onOpenServers,
                )
                QuickAction(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "Аккаунт",
                    subtitle = "Баланс, подписка и платежи",
                    onClick = onOpenAccount,
                )
                QuickAction(
                    icon = Icons.Rounded.Terminal,
                    title = "Логи",
                    subtitle = "Диагностика sing-box и VPN",
                    onClick = onOpenLogs,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = QberDim,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.size(5.dp))
            Text(
                text = "Android-клиент QberNet · обновления независимо",
                color = QberDim,
                fontSize = 9.sp,
            )
        }
    }
}

@Composable
private fun QuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(QberSurfaceHigh.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(QberPrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = QberSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.size(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = QberText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = QberDim, fontSize = 9.5.sp)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = QberDim)
    }
}
