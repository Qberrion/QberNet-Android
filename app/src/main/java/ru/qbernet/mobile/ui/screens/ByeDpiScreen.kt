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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.byedpi.ByeDpiEngine
import ru.qbernet.mobile.byedpi.ByeDpiPresets
import ru.qbernet.mobile.data.ByeDpiCheck
import ru.qbernet.mobile.data.TunnelKind
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.KeyValueRow
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.SectionTitle
import ru.qbernet.mobile.ui.components.StatusPill
import ru.qbernet.mobile.ui.components.Text
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText
import ru.qbernet.mobile.vpn.VpnStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ByeDpiScreen(
    state: UiState,
    onToggle: () -> Unit,
    onPresetChange: (String) -> Unit,
    onBlockQuicChange: (Boolean) -> Unit,
    onSaveLists: (String, String, String, String) -> Unit,
    onTest: () -> Unit,
    onDiagnostics: () -> Unit,
) {
    val active = state.vpnStatus == VpnStatus.Connected &&
        state.tunnelKind == TunnelKind.ByeDpi
    val busy = state.byeDpi.busy || state.vpnStatus == VpnStatus.Starting
    var domains by rememberSaveable { mutableStateOf(state.settings.byeDpiDomains) }
    var ips by rememberSaveable { mutableStateOf(state.settings.byeDpiIps) }
    var exclude by rememberSaveable { mutableStateOf(state.settings.byeDpiExclude) }
    var customArgs by rememberSaveable { mutableStateOf(state.settings.byeDpiCustomArgs) }

    LaunchedEffect(
        state.settings.byeDpiDomains,
        state.settings.byeDpiIps,
        state.settings.byeDpiExclude,
        state.settings.byeDpiCustomArgs,
    ) {
        domains = state.settings.byeDpiDomains
        ips = state.settings.byeDpiIps
        exclude = state.settings.byeDpiExclude
        customArgs = state.settings.byeDpiCustomArgs
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "обход dpi",
            title = "ByeDPI",
            subtitle = "Локальный обход блокировок без VPN-сервера. Работает поверх обычного интернета.",
        )

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(QberPrimary.copy(alpha = 0.18f), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = QberSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "ByeDPI (ciadpi)",
                            color = QberText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "MIT · локальный SOCKS5 · десинхронизация TLS",
                            color = QberDim,
                            fontSize = 8.5.sp,
                        )
                    }
                    StatusPill(
                        if (active) "включён" else "выключен",
                        if (active) QberGreen else QberDim,
                    )
                }
                Text(
                    if (active) {
                        "Трафик приложений идёт напрямую в интернет, но TLS/HTTP-пакеты " +
                            "специально фрагментируются, чтобы DPI не распознал соединение. " +
                            "VPN-сервер при этом выключен."
                    } else {
                        "Включите, чтобы обходить блокировки без VPN. При запуске обычный VPN " +
                            "отключается: два туннеля одновременно не работают."
                    },
                    color = QberDim,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
                KeyValueRow("Профиль", ByeDpiPresets.byId(state.settings.byeDpiPreset).title)
                if (active) {
                    KeyValueRow("Локальный прокси", "127.0.0.1:${ByeDpiEngine.port}")
                }
                Button(
                    onClick = onToggle,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) QberRed.copy(alpha = 0.85f) else QberPrimary,
                        contentColor = Color.White,
                    ),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(if (active) "Останавливаем…" else "Запускаем…", fontSize = 11.sp)
                    } else {
                        Icon(
                            if (active) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (active) "Выключить обход DPI" else "Включить обход DPI",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionTitle(
                    "Стратегия",
                    "Набор правил десинхронизации. Если сайт не открывается — попробуйте другую.",
                )
                ByeDpiPresets.all.forEach { preset ->
                    val selected = preset.id == state.settings.byeDpiPreset
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) QberPrimary.copy(alpha = 0.14f)
                                else QberSurfaceHigh.copy(alpha = 0.35f),
                            )
                            .clickable { onPresetChange(preset.id) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) QberPrimary else QberSurfaceHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                preset.title,
                                color = QberText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                preset.description,
                                color = QberDim,
                                fontSize = 8.5.sp,
                                lineHeight = 11.sp,
                            )
                        }
                    }
                }
                if (state.settings.byeDpiPreset == "custom") {
                    OutlinedTextField(
                        value = customArgs,
                        onValueChange = { customArgs = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Аргументы ciadpi", fontSize = 10.sp) },
                        placeholder = { Text("-d1 -s1+s -An", fontSize = 10.sp) },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        colors = byedpiFieldColors(),
                    )
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionTitle(
                    "Свои списки",
                    "Ограничить обход отдельными сайтами или исключить их.",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Блокировать QUIC (UDP 443)",
                            color = QberText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "YouTube и браузеры перейдут на TCP через обход DPI. Помогает, если видео не грузится.",
                            color = QberDim,
                            fontSize = 8.5.sp,
                            lineHeight = 12.sp,
                        )
                    }
                    Switch(
                        checked = state.settings.byeDpiBlockQuic,
                        onCheckedChange = onBlockQuicChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = QberPrimary,
                            uncheckedThumbColor = QberDim,
                            uncheckedTrackColor = QberSurfaceHigh,
                        ),
                    )
                }
                OutlinedTextField(
                    value = domains,
                    onValueChange = { domains = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Домены только для обхода", fontSize = 10.sp) },
                    placeholder = { Text("youtube.com\ndiscord.com", fontSize = 10.sp) },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = byedpiFieldColors(),
                )
                OutlinedTextField(
                    value = ips,
                    onValueChange = { ips = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("IP / CIDR только для обхода", fontSize = 10.sp) },
                    placeholder = { Text("203.0.113.0/24", fontSize = 10.sp) },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = byedpiFieldColors(),
                )
                OutlinedTextField(
                    value = exclude,
                    onValueChange = { exclude = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Исключения (напрямую)", fontSize = 10.sp) },
                    placeholder = { Text("bank.ru\n192.168.1.0/24", fontSize = 10.sp) },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = byedpiFieldColors(),
                )
                Button(
                    onClick = { onSaveLists(domains, ips, exclude, customArgs) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QberPrimary,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("Сохранить списки", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionTitle(
                    "Проверка доступа",
                    "Запросы идут через локальный ByeDPI, как в браузере.",
                    action = {
                        if (state.byeDpi.testedAt > 0) {
                            Text(
                                SimpleDateFormat("HH:mm", Locale.getDefault())
                                    .format(Date(state.byeDpi.testedAt)),
                                color = QberDim,
                                fontSize = 8.5.sp,
                            )
                        }
                    },
                )
                if (state.byeDpi.checks.isEmpty()) {
                    Text(
                        "Включите обход DPI, затем проверьте доступ к сервисам.",
                        color = QberDim,
                        fontSize = 9.sp,
                    )
                } else {
                    state.byeDpi.checks.forEach { check ->
                        CheckRow(check)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTest,
                        enabled = active && !state.byeDpi.testing,
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QberSurfaceHigh,
                            contentColor = QberText,
                        ),
                    ) {
                        if (state.byeDpi.testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = QberSecondary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (state.byeDpi.testing) "Проверяем…" else "Проверить",
                            fontSize = 10.sp,
                        )
                    }
                    Button(
                        onClick = onDiagnostics,
                        enabled = active && !state.byeDpi.testing,
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QberSurfaceHigh,
                            contentColor = QberText,
                        ),
                    ) {
                        Text("Диагностика", fontSize = 10.sp)
                    }
                }
            }
        }

        QCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Shield,
                    null,
                    tint = QberSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "UDP/QUIC идёт напрямую, TCP/TLS — через ByeDPI. " +
                        "WARP и VPN-серверы взаимоисключающи с обходом DPI.",
                    color = QberDim,
                    fontSize = 8.5.sp,
                    lineHeight = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun CheckRow(check: ByeDpiCheck) {
    val color = when (check.ok) {
        true -> QberGreen
        false -> QberRed
        null -> QberDim
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(check.title, color = QberText, fontSize = 10.5.sp, modifier = Modifier.weight(1f))
        Text(
            when {
                check.ms != null -> "${check.ms} мс"
                check.ok == true -> "OK"
                check.ok == false -> "нет"
                else -> "—"
            },
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (check.detail.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(check.detail, color = QberDim, fontSize = 8.sp)
        }
    }
}

@Composable
private fun byedpiFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = QberSecondary,
    unfocusedBorderColor = QberSurfaceHigh,
    focusedLabelColor = QberSecondary,
    unfocusedLabelColor = QberDim,
    focusedTextColor = QberText,
    unfocusedTextColor = QberText,
    cursorColor = QberSecondary,
)
