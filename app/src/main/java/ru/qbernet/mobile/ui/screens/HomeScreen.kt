package ru.qbernet.mobile.ui.screens

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.qbernet.mobile.data.SubscriptionInfo
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.Dot
import ru.qbernet.mobile.ui.components.MetricCard
import ru.qbernet.mobile.ui.components.ProtocolBadge
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.Sparkline
import ru.qbernet.mobile.ui.components.StatusPill
import ru.qbernet.mobile.ui.components.TrafficRing
import ru.qbernet.mobile.ui.components.flagEmoji
import ru.qbernet.mobile.ui.components.formatBytes
import ru.qbernet.mobile.ui.components.formatDuration
import ru.qbernet.mobile.ui.components.formatPing
import ru.qbernet.mobile.ui.components.formatSpeed
import ru.qbernet.mobile.ui.components.formatTraffic
import ru.qbernet.mobile.ui.components.initialOf
import ru.qbernet.mobile.ui.components.rememberVpnPermissionAction
import ru.qbernet.mobile.ui.components.serverDisplayName
import ru.qbernet.mobile.ui.components.vpnStatusColor
import ru.qbernet.mobile.ui.components.vpnStatusLabel
import ru.qbernet.mobile.ui.theme.QberAmber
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
    onPrepareVpn: () -> Intent?,
    onSmartConnect: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    val withVpn = rememberVpnPermissionAction(onPrepareVpn)
    val connected = state.vpnStatus == VpnStatus.Connected
    val busy = state.vpnStatus == VpnStatus.Starting
    val warpActive = state.tunnelKind == ru.qbernet.mobile.data.TunnelKind.Warp
    val byeDpiActive = state.tunnelKind == ru.qbernet.mobile.data.TunnelKind.ByeDpi
    val selected = state.servers.firstOrNull { it.id == state.selectedServerId }
        ?: state.servers.firstOrNull()
    val subscription = state.subscription
    val statusColor by animateColorAsState(
        targetValue = vpnStatusColor(state.vpnStatus),
        label = "home-status",
    )
    val activeSession = state.sessions.firstOrNull { it.endedAt == null }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connected, activeSession?.id) {
        while (connected) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val sessionMillis = if (activeSession != null) {
        (now - activeSession.startedAt).coerceAtLeast(0)
    } else {
        0L
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HomeHeader(
            state = state,
            statusColor = statusColor,
            onOpenSearch = onOpenSearch,
            onOpenAccount = onOpenAccount,
            onRefresh = onRefresh,
        )

        ConnectionCard(
            state = state,
            connected = connected,
            busy = busy,
            statusColor = statusColor,
            selectedName = when {
                warpActive -> "Cloudflare WARP"
                byeDpiActive -> "Обход DPI (ByeDPI)"
                else -> selected?.name
            },
            selectedHost = when {
                warpActive -> state.warp.endpoint
                byeDpiActive -> "локальный прокси · без VPN-сервера"
                else -> selected?.host
            },
            selectedProtocol = when {
                warpActive -> "WIREGUARD"
                byeDpiActive -> "BYEDPI"
                else -> selected?.protocol
            },
            selectedNetwork = when {
                warpActive -> "UDP"
                byeDpiActive -> "TCP"
                else -> selected?.network
            },
            selectedPing = if (warpActive || byeDpiActive) null else selected?.pingMs,
            sessionMillis = sessionMillis,
            byeDpi = byeDpiActive,
            onToggle = { if (connected) onDisconnect() else withVpn(onConnect) },
            onSmartConnect = { withVpn(onSmartConnect) },
            onOpenServers = onOpenServers,
        )

        SubscriptionCard(
            subscription = subscription,
            state = state,
            onOpenSubscriptions = onOpenSubscriptions,
            onOpenAccount = onOpenAccount,
        )

        SpeedCard(
            connected = connected,
            down = state.network.downMbps,
            up = state.network.upMbps,
            downHistory = state.network.downHistory,
            upHistory = state.network.upHistory,
            rxBytes = state.network.rxBytes,
            txBytes = state.network.txBytes,
        )

        StatsRow(state = state)

        QuickActions(
            onOpenServers = onOpenServers,
            onOpenSubscriptions = onOpenSubscriptions,
            onOpenDiagnostics = onOpenDiagnostics,
            onOpenLogs = onOpenLogs,
            onOpenSettings = onOpenSettings,
        )

        Text(
            text = "QberNet Android · отдельные обновления · Xray-core",
            color = QberDim,
            fontSize = 9.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HomeHeader(
    state: UiState,
    statusColor: Color,
    onOpenSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    onRefresh: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "QBERNET · ANDROID",
                color = QberSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.3.sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Rounded.Search, contentDescription = "Поиск", tint = QberDim)
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = QberDim)
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(QberPrimary, QberSecondary)),
                        CircleShape,
                    )
                    .clickable(onClick = onOpenAccount),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initialOf(state.userName.ifBlank { state.email }),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Обзор",
                    color = QberText,
                    fontSize = 29.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Состояние защиты и текущая сессия",
                    color = QberDim,
                    fontSize = 11.sp,
                )
            }
            StatusPill(vpnStatusLabel(state.vpnStatus), statusColor)
        }
    }
}

@Composable
private fun ConnectionCard(
    state: UiState,
    connected: Boolean,
    busy: Boolean,
    statusColor: Color,
    selectedName: String?,
    selectedHost: String?,
    selectedProtocol: String?,
    selectedNetwork: String?,
    selectedPing: Int?,
    sessionMillis: Long,
    byeDpi: Boolean = false,
    onToggle: () -> Unit,
    onSmartConnect: () -> Unit,
    onOpenServers: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    QCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            byeDpi && connected -> "Обход DPI включён"
                            connected -> "Соединение защищено"
                            else -> "Соединение выключено"
                        },
                        color = QberText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            byeDpi && connected -> "Трафик идёт напрямую, DPI обходится"
                            connected -> "Трафик направлен через выбранный сервер"
                            else -> "Поднимите TUN-туннель, чтобы скрыть IP"
                        },
                        color = QberDim,
                        fontSize = 9.5.sp,
                    )
                }
                StatusPill(if (connected) "Online" else "Offline", statusColor)
            }

            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(188.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (connected) {
                                listOf(
                                    QberGreen.copy(alpha = 0.30f),
                                    QberGreen.copy(alpha = 0.04f),
                                    Color.Transparent,
                                )
                            } else {
                                listOf(
                                    QberPrimary.copy(alpha = 0.38f),
                                    QberPrimary.copy(alpha = 0.06f),
                                    Color.Transparent,
                                )
                            },
                        ),
                    )
                    .border(
                        1.dp,
                        if (connected) {
                            QberGreen.copy(alpha = 0.55f)
                        } else {
                            QberPrimary.copy(alpha = 0.45f)
                        },
                        CircleShape,
                    )
                    .clickable(enabled = !busy, onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxWidth().height(188.dp)) {
                    val base = size.minDimension / 2f
                    val color = if (connected) QberGreen else QberPrimary
                    repeat(3) { index ->
                        val radius = base * (0.58f + index * 0.13f)
                        drawCircle(
                            color = color.copy(
                                alpha = if (connected) 0.10f * pulse else 0.06f,
                            ),
                            radius = radius,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 1.dp.toPx(),
                            ),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(38.dp),
                            color = QberSecondary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (connected) QberGreen else QberText,
                            modifier = Modifier.size(46.dp),
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        text = when {
                            busy -> "ПОДКЛЮЧЕНИЕ"
                            connected -> "ОТКЛЮЧИТЬ"
                            else -> "ПОДКЛЮЧИТЬ"
                        },
                        color = if (connected) QberGreen else QberText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                    if (connected) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatDuration(sessionMillis),
                            color = QberDim,
                            fontSize = 9.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val flag = selectedName?.let(::flagEmoji)
                        if (flag != null) {
                            Text(flag, fontSize = 16.sp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = selectedName?.let(::serverDisplayName) ?: "Сервер не выбран",
                            color = QberText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = selectedHost ?: "Обновите подписку",
                        color = QberDim,
                        fontSize = 8.5.sp,
                        maxLines = 1,
                    )
                }
                if (selectedProtocol != null) {
                    ProtocolBadge(selectedProtocol, selectedNetwork)
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onOpenServers, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.ChevronRight, null, tint = QberDim)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetaChip(
                    icon = Icons.Rounded.Public,
                    text = if (connected && !byeDpi) "IP скрыт" else "IP открыт",
                    color = if (connected && !byeDpi) QberGreen else QberAmber,
                )
                MetaChip(
                    icon = Icons.Rounded.Memory,
                    text = "xray",
                    color = QberSecondary,
                )
                MetaChip(
                    icon = Icons.Rounded.Speed,
                    text = formatPing(selectedPing),
                    color = QberText,
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                QberPrimary.copy(alpha = 0.30f),
                                QberSecondary.copy(alpha = 0.20f),
                            ),
                        ),
                        RoundedCornerShape(14.dp),
                    )
                    .clickable(enabled = !busy, onClick = onSmartConnect)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = QberSecondary)
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Умное подключение",
                        color = QberText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (byeDpi && connected) "Переключиться на VPN-сервер" else "Лучший сервер по пингу и избранному",
                        color = QberDim,
                        fontSize = 8.5.sp,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = QberDim)
            }
        }
    }
}

@Composable
private fun MetaChip(icon: ImageVector, text: String, color: Color) {
    Row(
        modifier = Modifier
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(12.dp))
        Text(text, color = color, fontSize = 8.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SubscriptionCard(
    subscription: SubscriptionInfo?,
    state: UiState,
    onOpenSubscriptions: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val used = subscription?.trafficUsedGb ?: 0.0
    val limit = subscription?.trafficLimitGb ?: 0.0
    val unlimited = limit <= 0.0
    val percent = if (unlimited) {
        1f
    } else {
        (used / limit).coerceIn(0.0, 1.0).toFloat()
    }
    val days = subscription?.daysLeft ?: 0
    val daysLabel = when {
        subscription == null -> "—"
        days > 9999 -> "∞"
        else -> "$days дн."
    }
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "АКТИВНАЯ ПОДПИСКА",
                        color = QberSecondary,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                    )
                    Text(
                        text = subscription?.plan?.takeUnless { it == "null" } ?: "QberNet",
                        color = QberText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = when {
                        subscription == null -> "нет данных"
                        subscription.isExpired -> "истекла"
                        subscription.isLimited -> "лимит"
                        subscription.isTrial -> "trial"
                        subscription.isActive -> "активна"
                        else -> subscription.status
                    },
                    color = when {
                        subscription == null -> QberDim
                        subscription.isExpired || subscription.isLimited -> QberRed
                        subscription.isActive -> QberGreen
                        else -> QberAmber
                    },
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onOpenSubscriptions, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.ChevronRight, null, tint = QberDim)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrafficRing(progress = percent, ringSize = 96.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (unlimited) "∞" else "${(percent * 100).toInt()}%",
                            color = QberText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            text = if (unlimited) "безлимит" else "трафика",
                            color = QberDim,
                            fontSize = 8.sp,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FactRow("Осталось", daysLabel)
                    FactRow(
                        "Устройства",
                        subscription?.deviceLimit?.takeIf { it > 0 }?.let { "до $it" } ?: "—",
                    )
                    FactRow(
                        "Трафик",
                        if (subscription == null) "—" else formatTraffic(used, limit),
                        QberSecondary,
                    )
                    FactRow(
                        "Автоплатёж",
                        when {
                            subscription == null -> "—"
                            subscription.autopayEnabled -> "вкл."
                            else -> "выкл."
                        },
                        if (subscription?.autopayEnabled == true) QberGreen else QberDim,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(QberSurfaceHigh),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(percent)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.horizontalGradient(listOf(QberSecondary, QberPrimary)),
                        ),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeActionButton(
                    text = "Продлить",
                    icon = Icons.Rounded.VerifiedUser,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenAccount,
                )
                HomeActionButton(
                    text = "Пополнить",
                    icon = Icons.Rounded.AccountBalanceWallet,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenAccount,
                )
            }
            Text(
                text = when {
                    subscription == null -> "Обновите подписку на главной"
                    subscription.requiresTariffSelection ->
                        "В кабинете не выбран тариф — продление может не сработать"
                    subscription.expiresAt.isNotBlank() ->
                        "Действует до ${subscription.expiresAt.take(10).replace("-", ".")}"
                    else -> "Тариф ${subscription.plan}"
                },
                color = if (subscription?.requiresTariffSelection == true) QberAmber else QberDim,
                fontSize = 8.5.sp,
            )
        }
    }
}

@Composable
private fun FactRow(label: String, value: String, color: Color = QberText) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = QberDim, fontSize = 9.sp, modifier = Modifier.weight(1f))
        Text(value, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HomeActionButton(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .background(QberSurfaceHigh.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = QberSecondary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, color = QberText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SpeedCard(
    connected: Boolean,
    down: Float,
    up: Float,
    downHistory: List<Float>,
    upHistory: List<Float>,
    rxBytes: Long,
    txBytes: Long,
) {
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "СКОРОСТЬ",
                        color = QberSecondary,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                    )
                    Text(
                        if (connected) "Live" else "Ожидание",
                        color = QberText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Icon(Icons.Rounded.Bolt, null, tint = if (connected) QberGreen else QberDim)
            }
            SpeedRow(
                icon = Icons.Rounded.Download,
                label = "Загрузка",
                value = down,
                points = downHistory,
                color = QberSecondary,
            )
            SpeedRow(
                icon = Icons.Rounded.Upload,
                label = "Отдача",
                value = up,
                points = upHistory,
                color = QberPrimary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(QberSurfaceHigh.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "↓ ${formatBytes(rxBytes)}",
                    color = QberDim,
                    fontSize = 9.sp,
                )
                Text(
                    "↑ ${formatBytes(txBytes)}",
                    color = QberDim,
                    fontSize = 9.sp,
                )
                Text(
                    if (connected) "за сессию" else "нет сессии",
                    color = QberDim,
                    fontSize = 9.sp,
                )
            }
        }
    }
}

@Composable
private fun SpeedRow(
    icon: ImageVector,
    label: String,
    value: Float,
    points: List<Float>,
    color: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.width(84.dp)) {
            Text(
                text = formatSpeed(value),
                color = QberText,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("Мбит/с · $label", color = QberDim, fontSize = 8.sp)
        }
        Sparkline(
            points = points,
            color = color,
            modifier = Modifier
                .weight(1f)
                .height(34.dp),
        )
    }
}

@Composable
private fun StatsRow(state: UiState) {
    val bestPing = state.servers.mapNotNull { it.pingMs }.minOrNull()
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
            icon = Icons.Rounded.StarRate,
            label = "Избранное",
            value = state.favorites.size.toString(),
            accent = QberAmber,
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            icon = Icons.Rounded.Timer,
            label = "Сессий",
            value = state.sessions.size.toString(),
            accent = QberPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickActions(
    onOpenServers: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Быстрые действия",
                color = QberText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "всё под рукой",
                color = QberDim,
                fontSize = 9.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAction(
                icon = Icons.Rounded.Dns,
                title = "Серверы",
                subtitle = "выбор и пинг",
                modifier = Modifier.weight(1f),
                onClick = onOpenServers,
            )
            QuickAction(
                icon = Icons.Rounded.Layers,
                title = "Подписки",
                subtitle = "Источники",
                modifier = Modifier.weight(1f),
                onClick = onOpenSubscriptions,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAction(
                icon = Icons.Rounded.Insights,
                title = "Диагностика",
                subtitle = "IP и DNS",
                modifier = Modifier.weight(1f),
                onClick = onOpenDiagnostics,
            )
            QuickAction(
                icon = Icons.Rounded.Terminal,
                title = "Логи",
                subtitle = "xray",
                modifier = Modifier.weight(1f),
                onClick = onOpenLogs,
            )
        }
        QuickAction(
            icon = Icons.Rounded.Settings,
            title = "Настройки",
            subtitle = "DNS, TUN, split tunneling и эксперт-режим",
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenSettings,
        )
    }
}

private const val stateCountPlaceholder = "выбор и пинг"

@Composable
private fun QuickAction(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(QberSurfaceHigh.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(QberPrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = QberSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = QberText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = QberDim, fontSize = 8.5.sp, maxLines = 1)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = QberDim, modifier = Modifier.size(16.dp))
    }
}
