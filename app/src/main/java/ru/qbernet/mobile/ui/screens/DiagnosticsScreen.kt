package ru.qbernet.mobile.ui.screens

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.qbernet.mobile.data.ConnectionSession
import ru.qbernet.mobile.data.DiagnosticsInfo
import ru.qbernet.mobile.data.DnsEntry
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.data.PingMethod
import ru.qbernet.mobile.data.PingSummary
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.Dot
import ru.qbernet.mobile.ui.components.EmptyState
import ru.qbernet.mobile.ui.components.KeyValueRow
import ru.qbernet.mobile.ui.components.MetricCard
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.StatusPill
import ru.qbernet.mobile.ui.components.formatBytes
import ru.qbernet.mobile.ui.components.formatDateTime
import ru.qbernet.mobile.ui.components.formatDuration
import ru.qbernet.mobile.ui.components.formatPing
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
fun DiagnosticsScreen(
    state: UiState,
    onCheck: () -> Unit,
    onMeasurePing: () -> Unit,
) {
    val context = LocalContext.current
    val connected = state.vpnStatus == VpnStatus.Connected
    val info = state.diagnostics
    val expectedDns = dnsHost(state.settings.dns)
    val vpnDns = info?.systemDns
        ?.firstOrNull { it.interfaceName.startsWith("tun") }
        ?.servers
        ?.firstOrNull()
    val allSystemsDns = info?.systemDns.orEmpty().flatMap { it.servers }
    val dnsOk = expectedDns != null && allSystemsDns.any {
        it == expectedDns || it.split("/").firstOrNull() == expectedDns
    }
    val ipv6Leak = connected && !state.settings.ipv6 && !info?.ipv6.isNullOrBlank()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val activeSession = state.sessions.firstOrNull { it.endedAt == null }
    val sessionMillis = if (connected && activeSession != null) {
        (now - activeSession.startedAt).coerceAtLeast(0)
    } else {
        0L
    }
    LaunchedEffect(connected, activeSession?.id) {
        while (connected) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "проверка сети",
            title = "Диагностика",
            subtitle = "IP, DNS, утечки, задержка и история подключений.",
            actions = {
                IconButton(onClick = onCheck, enabled = !state.diagnosticsBusy) {
                    if (state.diagnosticsBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            color = QberSecondary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Проверить", tint = QberDim)
                    }
                }
                IconButton(
                    onClick = {
                        val report = buildReport(state, info, expectedDns, ipv6Leak)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "QberNet diagnostics")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(intent, "Поделиться отчётом")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }.onFailure {
                            Toast.makeText(context, "Не удалось поделиться", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Поделиться", tint = QberDim)
                }
            },
        )

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "IP И МАРШРУТ",
                            color = QberSecondary,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                        )
                        Text(
                            "Публичный адрес",
                            color = QberText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    StatusPill(if (connected) "VPN" else "direct", if (connected) QberGreen else QberAmber)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetricCard(
                        icon = Icons.Rounded.Public,
                        label = "IP",
                        value = info?.ip ?: "—",
                        modifier = Modifier.weight(1.3f),
                    )
                    MetricCard(
                        icon = Icons.Rounded.Insights,
                        label = "Страна / город",
                        value = listOfNotNull(info?.country, info?.city).joinToString(" · ").ifBlank { "—" },
                        modifier = Modifier.weight(1.7f),
                    )
                }
                KeyValueRow("Провайдер", info?.provider ?: "—")
                KeyValueRow("IPv6", info?.ipv6 ?: "недоступен", valueColor = if (ipv6Leak) QberRed else QberText)
                KeyValueRow(
                    "Проверено",
                    info?.checkedAt?.takeIf { it > 0 }?.let(::formatDateTime) ?: "ещё не проверялось",
                )
                if (ipv6Leak) {
                    WarningNote(
                        "IPv6 доступен, хотя IPv6 в VPN выключен. Возможна утечка IPv6-трафика.",
                    )
                }
                if (connected && expectedDns != null && !dnsOk) {
                    WarningNote("DNS-резолвер не совпадает с ожидаемым $expectedDns.")
                }
                if (connected && expectedDns == null && vpnDns == null) {
                    WarningNote("Не удалось определить DNS VPN. Проверьте настройки DNS.")
                }
                if (connected && info != null && info.ipv6.isNullOrBlank()) {
                    OkNote("IPv6-утечка не обнаружена: IPv6 недоступен.")
                }
                Button(
                    onClick = onCheck,
                    enabled = !state.diagnosticsBusy,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QberPrimary,
                        contentColor = Color.White,
                    ),
                ) {
                    if (state.diagnosticsBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Search, null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.diagnosticsBusy) "Проверяем…" else "Проверить сеть", fontSize = 11.sp)
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    "DNS И УТЕЧКИ",
                    color = QberSecondary,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                )
                KeyValueRow("Ожидаемый DNS", expectedDns ?: "из подписки")
                KeyValueRow("DNS VPN", vpnDns ?: "—")
                if (state.settings.dns.isNotBlank()) {
                    Text(
                        state.settings.dns,
                        color = QberDim,
                        fontSize = 8.5.sp,
                    )
                }
                Text("Системные DNS", color = QberDim, fontSize = 9.sp)
                if (info?.systemDns.isNullOrEmpty()) {
                    Text(
                        "Нет данных о системных DNS. Нажмите «Проверить сеть».",
                        color = QberDim,
                        fontSize = 9.sp,
                    )
                } else {
                    info?.systemDns?.forEach { entry ->
                        DnsRow(entry)
                    }
                }
                if (connected && expectedDns != null) {
                    if (dnsOk) {
                        OkNote("DNS защищён: системный резолвер совпадает с настройкой.")
                    } else {
                        WarningNote("DNS-запросы могут идти мимо VPN.")
                    }
                }
            }
        }

        PingSummaryCard(
            state = state,
            onMeasurePing = onMeasurePing,
        )

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "ИСТОРИЯ",
                            color = QberSecondary,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                        )
                        Text(
                            "Последние подключения",
                            color = QberText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        "сессий: ${state.sessions.size}",
                        color = QberDim,
                        fontSize = 9.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetricCard(
                        icon = Icons.Rounded.Download,
                        label = "Скачано за сессию",
                        value = formatBytes(state.network.rxBytes),
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        icon = Icons.Rounded.Upload,
                        label = "Отправлено",
                        value = formatBytes(state.network.txBytes),
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        icon = Icons.Rounded.Timer,
                        label = "Длительность",
                        value = if (connected) formatDuration(sessionMillis) else "—",
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.sessions.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Timer,
                        title = "История пуста",
                        subtitle = "Подключитесь к серверу, чтобы появилась первая сессия.",
                    )
                } else {
                    state.sessions.take(10).forEach { session ->
                        SessionRow(
                            session = session,
                            active = connected && session.id == activeSession?.id,
                            currentRx = state.network.rxBytes,
                            currentTx = state.network.txBytes,
                            now = now,
                        )
                    }
                }
                Text(
                    "Отчёт включает настройки, IP, DNS, пинг и последние строки логов. " +
                        "Пароли и токены в него не попадают.",
                    color = QberDim,
                    fontSize = 8.5.sp,
                    lineHeight = 12.sp,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PingSummaryCard(
    state: UiState,
    onMeasurePing: () -> Unit,
) {
    val summary = state.pingSummary
    val selected = state.servers.firstOrNull { it.id == state.selectedServerId }
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ПИНГ",
                        color = QberSecondary,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                    )
                    Text(
                        "Задержка и потери",
                        color = QberText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(onClick = onMeasurePing, enabled = !state.pingBusy) {
                    if (state.pingBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = QberSecondary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Search, null, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(if (state.pingBusy) "Измеряем…" else "5 проб", fontSize = 10.sp)
                }
            }
            Text(
                text = selected?.let {
                    "${it.name} · ${it.host}:${it.port} · ${pingMethodName(state.settings.pingMethod)}"
                } ?: "Сервер не выбран",
                color = QberDim,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PingMetric("Мин", summary.min, Modifier.weight(1f))
                PingMetric("Сред", summary.average, Modifier.weight(1f))
                PingMetric("Макс", summary.max, Modifier.weight(1f))
                PingMetric("Джиттер", summary.jitter, Modifier.weight(1f))
            }
            if (summary.samples.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val max = summary.samples.filterNotNull().maxOrNull()?.coerceAtLeast(1) ?: 1
                    summary.samples.forEach { sample ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(
                                        if (sample == null) {
                                            8.dp
                                        } else {
                                            (12 + (sample.toFloat() / max) * 38).dp
                                        },
                                    )
                                    .background(
                                        if (sample == null) QberRed.copy(alpha = 0.4f) else QberSecondary,
                                        RoundedCornerShape(4.dp),
                                    ),
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = sample?.toString() ?: "—",
                                color = if (sample == null) QberRed else QberDim,
                                fontSize = 7.5.sp,
                            )
                        }
                    }
                }
                Text(
                    "Потери: ${summary.lossPercent}%",
                    color = if (summary.lossPercent > 0) QberRed else QberGreen,
                    fontSize = 8.5.sp,
                )
            } else {
                Text(
                    "Нажмите «5 проб», чтобы измерить min / avg / max, джиттер и потери.",
                    color = QberDim,
                    fontSize = 9.sp,
                )
            }
        }
    }
}

@Composable
private fun PingMetric(label: String, value: Int?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(QberSurfaceHigh.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(label, color = QberDim, fontSize = 7.5.sp)
        Text(
            if (value != null) "$value мс" else "—",
            color = QberText,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun DnsRow(entry: DnsEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberSurfaceHigh.copy(alpha = 0.38f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(if (entry.interfaceName.startsWith("tun")) QberGreen else QberDim, 5)
        Spacer(Modifier.width(6.dp))
        Text(
            entry.interfaceName,
            color = QberText,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.4f),
        )
        Text(
            entry.servers.joinToString(", "),
            color = QberDim,
            fontSize = 8.5.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SessionRow(
    session: ConnectionSession,
    active: Boolean,
    currentRx: Long,
    currentTx: Long,
    now: Long,
) {
    val rx = if (active) currentRx else session.rxBytes
    val tx = if (active) currentTx else session.txBytes
    val duration = if (active) now - session.startedAt else (session.endedAt ?: now) - session.startedAt
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberSurfaceHigh.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(if (active) QberGreen else QberDim, 6)
        Spacer(Modifier.width(7.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                session.serverName.ifBlank { "—" },
                color = QberText,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${formatDateTime(session.startedAt)} · ${formatDuration(duration)} · ${session.protocol}",
                color = QberDim,
                fontSize = 8.sp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("↓ ${formatBytes(rx)}", color = QberDim, fontSize = 8.sp)
            Text("↑ ${formatBytes(tx)}", color = QberDim, fontSize = 8.sp)
        }
    }
}

@Composable
private fun WarningNote(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberAmber.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Warning, null, tint = QberAmber, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = QberAmber, fontSize = 8.5.sp, lineHeight = 12.sp)
    }
}

@Composable
private fun OkNote(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberGreen.copy(alpha = 0.09f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = QberGreen, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = QberGreen, fontSize = 8.5.sp, lineHeight = 12.sp)
    }
}

private fun pingMethodName(method: PingMethod): String = when (method) {
    PingMethod.Icmp -> "ICMP"
    PingMethod.Tcp -> "TCP"
    PingMethod.Proxy -> "через прокси"
}

private fun dnsHost(raw: String): String? {
    if (raw.isBlank()) return null
    val withoutScheme = raw.substringAfter("://", raw)
    val host = withoutScheme
        .substringBefore('/')
        .substringBefore(':')
        .trim()
    return host.takeIf { it.isNotBlank() }
}

private fun buildReport(
    state: UiState,
    info: DiagnosticsInfo?,
    expectedDns: String?,
    ipv6Leak: Boolean,
): String {
    val lines = mutableListOf<String>()
    lines += "QberNet Android ${state.version}"
    lines += "Диагностика: ${formatDateTime(System.currentTimeMillis())}"
    lines += "VPN: ${if (state.vpnStatus == VpnStatus.Connected) "подключён" else "выключен"}"
    lines += "Сервер: ${state.servers.firstOrNull { it.id == state.selectedServerId }?.name ?: "—"}"
    lines += "IP: ${info?.ip ?: "—"}"
    lines += "Страна/город: ${listOfNotNull(info?.country, info?.city).joinToString(" · ")}"
    lines += "Провайдер: ${info?.provider ?: "—"}"
    lines += "IPv6: ${info?.ipv6 ?: "недоступен"}${if (ipv6Leak) " (возможна утечка)" else ""}"
    lines += "Ожидаемый DNS: ${expectedDns ?: "из подписки"}"
    lines += "Системные DNS:"
    info?.systemDns?.forEach { entry ->
        lines += "  ${entry.interfaceName}: ${entry.servers.joinToString(", ")}"
    }
    lines += "Пинг: ${formatPing(state.pingSummary.average)} · потери ${state.pingSummary.lossPercent}%"
    lines += "Скачано за сессию: ${formatBytes(state.network.rxBytes)}"
    lines += "Отправлено: ${formatBytes(state.network.txBytes)}"
    lines += "Настройки: MTU=${state.settings.mtu}, IPv6=${state.settings.ipv6}, " +
        "DNS=${state.settings.dns.ifBlank { "из подписки" }}, split=${state.settings.splitMode.name}, " +
        "ping=${state.settings.pingMethod.name}"
    lines += ""
    lines += "Логи (последние 60 строк):"
    lines += LogStore.entries.value.takeLast(60).joinToString("\n") {
        "${it.time} ${it.level.name.uppercase()} ${it.scope}: ${it.message}"
    }
    return lines.joinToString("\n")
}
