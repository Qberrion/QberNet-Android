package ru.qbernet.mobile.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.AppLanguage
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.PingMethod
import ru.qbernet.mobile.data.RoutingPreset
import ru.qbernet.mobile.data.SettingsLevel
import ru.qbernet.mobile.data.SplitMode
import ru.qbernet.mobile.data.TunStack
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.FilterChip
import ru.qbernet.mobile.ui.components.KeyValueRow
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.SectionTitle
import ru.qbernet.mobile.ui.components.Segmented
import ru.qbernet.mobile.ui.components.StatusPill
import ru.qbernet.mobile.ui.theme.QberAmber
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText
import ru.qbernet.mobile.vpn.VpnStatus

private val dnsPresets = listOf(
    "Cloudflare" to "https://1.1.1.1/dns-query",
    "Google" to "https://dns.google/dns-query",
    "Quad9" to "https://dns.quad9.net/dns-query",
    "AdGuard" to "https://dns.adguard-dns.com/dns-query",
)

@Composable
fun SettingsScreen(
    state: UiState,
    onSave: (AppSettings) -> Unit,
    onLogout: () -> Unit,
    onCheckUpdates: () -> Unit,
    onSplitModeChange: (SplitMode) -> Unit,
    onOpenSplitApps: () -> Unit,
    onReset: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    val context = LocalContext.current
    var mtu by rememberSaveable { mutableStateOf(state.settings.mtu.toString()) }
    var dns by rememberSaveable { mutableStateOf(state.settings.dns) }
    var ipv6 by rememberSaveable { mutableStateOf(state.settings.ipv6) }
    var allowLan by rememberSaveable { mutableStateOf(state.settings.allowLan) }
    var autoConnect by rememberSaveable { mutableStateOf(state.settings.autoConnect) }
    var pingMethod by rememberSaveable { mutableStateOf(state.settings.pingMethod) }
    var pingOnLaunch by rememberSaveable { mutableStateOf(state.settings.pingOnLaunch) }
    var tunStack by rememberSaveable { mutableStateOf(state.settings.tunStack) }
    var strictRoute by rememberSaveable { mutableStateOf(state.settings.strictRoute) }
    var routingPreset by rememberSaveable { mutableStateOf(state.settings.routingPreset) }
    var bypassDomains by rememberSaveable { mutableStateOf(state.settings.bypassDomains) }
    var bypassIps by rememberSaveable { mutableStateOf(state.settings.bypassIps) }
    var logLevel by rememberSaveable { mutableStateOf(state.settings.logLevel) }
    var mux by rememberSaveable { mutableStateOf(state.settings.mux) }
    var muxProtocol by rememberSaveable { mutableStateOf(state.settings.muxProtocol) }
    var muxStreams by rememberSaveable { mutableStateOf(state.settings.muxMaxStreams.toString()) }
    var muxPadding by rememberSaveable { mutableStateOf(state.settings.muxPadding) }
    var fragment by rememberSaveable { mutableStateOf(state.settings.fragment) }
    var fragmentDelay by rememberSaveable { mutableStateOf(state.settings.fragmentFallbackDelay) }
    var resetArmed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(
        state.settings.mtu,
        state.settings.dns,
        state.settings.ipv6,
        state.settings.allowLan,
        state.settings.autoConnect,
        state.settings.pingMethod,
        state.settings.pingOnLaunch,
        state.settings.tunStack,
        state.settings.strictRoute,
        state.settings.routingPreset,
        state.settings.bypassDomains,
        state.settings.bypassIps,
        state.settings.logLevel,
        state.settings.mux,
        state.settings.muxProtocol,
        state.settings.muxMaxStreams,
        state.settings.muxPadding,
        state.settings.fragment,
        state.settings.fragmentFallbackDelay,
    ) {
        mtu = state.settings.mtu.toString()
        dns = state.settings.dns
        ipv6 = state.settings.ipv6
        allowLan = state.settings.allowLan
        autoConnect = state.settings.autoConnect
        pingMethod = state.settings.pingMethod
        pingOnLaunch = state.settings.pingOnLaunch
        tunStack = state.settings.tunStack
        strictRoute = state.settings.strictRoute
        routingPreset = state.settings.routingPreset
        bypassDomains = state.settings.bypassDomains
        bypassIps = state.settings.bypassIps
        logLevel = state.settings.logLevel
        mux = state.settings.mux
        muxProtocol = state.settings.muxProtocol
        muxStreams = state.settings.muxMaxStreams.toString()
        muxPadding = state.settings.muxPadding
        fragment = state.settings.fragment
        fragmentDelay = state.settings.fragmentFallbackDelay
    }

    fun draft(): AppSettings = state.settings.copy(
        mtu = mtu.toIntOrNull() ?: state.settings.mtu,
        dns = dns.trim(),
        ipv6 = ipv6,
        allowLan = allowLan,
        autoConnect = autoConnect,
        pingMethod = pingMethod,
        pingOnLaunch = pingOnLaunch,
        tunStack = tunStack,
        strictRoute = strictRoute,
        routingPreset = routingPreset,
        bypassDomains = bypassDomains.trim(),
        bypassIps = bypassIps.trim(),
        logLevel = logLevel,
        mux = mux,
        muxProtocol = muxProtocol,
        muxMaxStreams = muxStreams.toIntOrNull()?.coerceIn(1, 256) ?: state.settings.muxMaxStreams,
        muxPadding = muxPadding,
        fragment = fragment,
        fragmentFallbackDelay = fragmentDelay.trim().ifBlank { "500ms" },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "конфигурация",
            title = "Настройки",
            subtitle = "Базовые и экспертные параметры VPN. Изменения применяются после сохранения.",
            actions = {
                IconButton(onOpenSearch) {
                    Icon(Icons.Rounded.Search, contentDescription = "Поиск", tint = QberDim)
                }
            },
        )

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionTitle(
                    title = "Язык интерфейса",
                    subtitle = "Русский или английский. Применяется сразу.",
                )
                Segmented(
                    options = listOf(
                        AppLanguage.Ru to "Русский",
                        AppLanguage.En to "English",
                    ),
                    selected = state.settings.language,
                    onSelect = { language ->
                        onSave(state.settings.copy(language = language))
                    },
                )
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionTitle(
                    title = "Уровень доступа",
                    subtitle = "Новичок — безопасные параметры. Эксперт — DNS, TUN и маршрутизация.",
                )
                Segmented(
                    options = listOf(
                        SettingsLevel.Novice to "Новичок",
                        SettingsLevel.Expert to "Эксперт",
                    ),
                    selected = state.settings.settingsLevel,
                    onSelect = { level ->
                        onSave(draft().copy(settingsLevel = level))
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        if (state.settings.settingsLevel == SettingsLevel.Expert) "expert" else "novice",
                        QberSecondary,
                    )
                    StatusPill(
                        if (state.vpnStatus == VpnStatus.Connected) "ядро запущено" else "готово",
                        if (state.vpnStatus == VpnStatus.Connected) QberGreen else QberDim,
                    )
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Движок туннеля", "В Android используется sing-box через libbox")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(QberPrimary.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Memory, null, tint = QberSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("sing-box 1.12.25", color = QberText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "VLESS · VMess · Trojan · Hysteria2 · TUIC · Shadowsocks",
                            color = QberDim,
                            fontSize = 8.5.sp,
                        )
                    }
                }
                Text(
                    "Xray и mihomo как ядра недоступны: Android-ядро — libbox. Профили Clash/YAML, " +
                        "Xray JSON и списки ссылок импортируются и конвертируются в sing-box.",
                    color = QberDim,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                SectionTitle("Соединение", "MTU, DNS, IPv6 и поведение при запуске")
                OutlinedTextField(
                    value = mtu,
                    onValueChange = { mtu = it.filter(Char::isDigit).take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("MTU (1200–9000)", fontSize = 10.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = settingsFieldColors(),
                )

                Text("DNS", color = QberDim, fontSize = 9.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    dnsPresets.forEach { (label, value) ->
                        FilterChip(
                            text = label,
                            selected = dns == value,
                            onClick = { dns = value },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedTextField(
                    value = dns,
                    onValueChange = { dns = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Свой DNS (DoH/DoT/IP)", fontSize = 10.sp) },
                    placeholder = { Text("https://1.1.1.1/dns-query", fontSize = 10.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = settingsFieldColors(),
                )
                if (dns.isNotBlank() && !dns.contains("://") && !dns.contains('.')) {
                    Text(
                        "Проверьте адрес DNS: нужен IP, хост или URL с http(s)/tls/quic.",
                        color = QberAmber,
                        fontSize = 8.5.sp,
                    )
                }

                ToggleRow(
                    title = "IPv6",
                    subtitle = "Добавлять IPv6-адрес и маршрут в TUN",
                    checked = ipv6,
                    onChange = { ipv6 = it },
                )
                ToggleRow(
                    title = "Обход локальной сети",
                    subtitle = "Не заворачивать 10/8, 172.16/12, 192.168/16 в туннель",
                    checked = allowLan,
                    onChange = { allowLan = it },
                )
                ToggleRow(
                    title = "Автоподключение",
                    subtitle = "Подключать VPN при запуске приложения",
                    checked = autoConnect,
                    onChange = { autoConnect = it },
                )

                Text("Метод пинга", color = QberDim, fontSize = 9.sp)
                Segmented(
                    options = listOf(
                        PingMethod.Icmp to "ICMP",
                        PingMethod.Tcp to "TCP",
                        PingMethod.Proxy to "Прокси",
                    ),
                    selected = pingMethod,
                    onSelect = { pingMethod = it },
                )
                Text(
                    when (pingMethod) {
                        PingMethod.Icmp -> "Системный ICMP ping. Быстро и без VPN."
                        PingMethod.Tcp -> "TCP-подключение до host:port. Работает без VPN."
                        PingMethod.Proxy -> "Временное ядро sing-box поднимает каждый сервер и проверяет его через SOCKS5. Медленнее, но показывает реальную доступность через прокси."
                    },
                    color = QberDim,
                    fontSize = 8.5.sp,
                    lineHeight = 12.sp,
                )
                ToggleRow(
                    title = "Пинг при запуске",
                    subtitle = "Проверять все серверы после входа",
                    checked = pingOnLaunch,
                    onChange = { pingOnLaunch = it },
                )

                SaveButton(onClick = { onSave(draft()) })
            }
        }

        SplitTunnelCard(
            settings = state.settings,
            onModeChange = onSplitModeChange,
            onOpenApps = onOpenSplitApps,
        )

        if (state.settings.settingsLevel == SettingsLevel.Expert) {
            QCard {
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    SectionTitle("TUN и логи", "Экспертные параметры ядра")
                    Text("Стек TUN", color = QberDim, fontSize = 9.sp)
                    Segmented(
                        options = listOf(
                            TunStack.Mixed to "mixed",
                            TunStack.System to "system",
                            TunStack.Gvisor to "gvisor",
                        ),
                        selected = tunStack,
                        onSelect = { tunStack = it },
                    )
                    ToggleRow(
                        title = "Strict route",
                        subtitle = "Не выпускать трафик мимо TUN",
                        checked = strictRoute,
                        onChange = { strictRoute = it },
                    )
                    Text("Уровень логов", color = QberDim, fontSize = 9.sp)
                    Segmented(
                        options = LogLevel.entries.map { it to it.name.lowercase() },
                        selected = logLevel,
                        onSelect = { logLevel = it },
                    )
                }
            }

            QCard {
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    SectionTitle(
                        "Mux и фрагментация",
                        "Мультиплексирование соединений и дробление TLS-рукопожатия",
                    )
                    ToggleRow(
                        title = "Mux",
                        subtitle = "Несколько потоков через одно соединение. Не применяется к Hysteria2, TUIC и WireGuard.",
                        checked = mux,
                        onChange = { mux = it },
                    )
                    if (mux) {
                        Text("Протокол mux", color = QberDim, fontSize = 9.sp)
                        Segmented(
                            options = listOf(
                                "smux" to "smux",
                                "yamux" to "yamux",
                                "h2mux" to "h2mux",
                            ),
                            selected = muxProtocol,
                            onSelect = { muxProtocol = it },
                        )
                        OutlinedTextField(
                            value = muxStreams,
                            onValueChange = { muxStreams = it.filter(Char::isDigit).take(3) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Одновременных потоков (1–256)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                        ToggleRow(
                            title = "Padding",
                            subtitle = "Добивать пакеты mux до одинакового размера",
                            checked = muxPadding,
                            onChange = { muxPadding = it },
                        )
                    }
                    ToggleRow(
                        title = "Фрагментация TLS",
                        subtitle = "Дробить TLS ClientHello, чтобы обойти DPI",
                        checked = fragment,
                        onChange = { fragment = it },
                    )
                    if (fragment) {
                        OutlinedTextField(
                            value = fragmentDelay,
                            onValueChange = { fragmentDelay = it.take(12) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Fallback delay", fontSize = 10.sp) },
                            placeholder = { Text("500ms", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                    }
                    Text(
                        "Шум (noise) в Android-сборке недоступен: он есть только в Xray-core, " +
                            "а здесь используется sing-box. Фрагментация TLS решает ту же задачу.",
                        color = QberDim,
                        fontSize = 8.5.sp,
                        lineHeight = 12.sp,
                    )
                    SaveButton(onClick = { onSave(draft()) })
                }
            }

            QCard {
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    SectionTitle("Маршрутизация", "Пресеты Happ-подобной маршрутизации")
                    Segmented(
                        options = listOf(
                            RoutingPreset.Global to "Весь трафик через VPN",
                            RoutingPreset.RuDirect to "RU напрямую",
                        ),
                        selected = routingPreset,
                        onSelect = { routingPreset = it },
                    )
                    Text(
                        if (routingPreset == RoutingPreset.RuDirect) {
                            "Домены .ru/.su/.рф идут напрямую, остальное — через VPN."
                        } else {
                            "Весь трафик идёт через выбранный сервер."
                        },
                        color = QberDim,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                    OutlinedTextField(
                        value = bypassDomains,
                        onValueChange = { bypassDomains = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Домены напрямую", fontSize = 10.sp) },
                        placeholder = { Text("example.org\nanother.site", fontSize = 10.sp) },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        colors = settingsFieldColors(),
                    )
                    OutlinedTextField(
                        value = bypassIps,
                        onValueChange = { bypassIps = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("IP / CIDR напрямую", fontSize = 10.sp) },
                        placeholder = { Text("203.0.113.0/24\n10.0.0.0/8", fontSize = 10.sp) },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        colors = settingsFieldColors(),
                    )
                    Text(
                        "Правила применяются к следующему подключению. " +
                            "Ошибочные значения могут оставить без сети.",
                        color = QberAmber,
                        fontSize = 8.5.sp,
                        lineHeight = 12.sp,
                    )
                    SaveButton(onClick = { onSave(draft()) })
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionTitle("Kill switch", "Системная защита Android")
                Text(
                    "В Android это «Always-on VPN» + «Block connections without VPN». " +
                        "Включите оба пункта для QberNet в системных настройках VPN — " +
                        "при падении туннеля интернет будет заблокирован.",
                    color = QberDim,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_VPN_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.VerifiedUser, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Открыть настройки VPN Android", fontSize = 10.sp)
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionTitle("Сервис", "Обновления, поиск и сброс")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onCheckUpdates) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Обновления", fontSize = 10.sp)
                    }
                    TextButton(onClick = onOpenSearch) {
                        Icon(Icons.Rounded.Search, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Поиск и команды", fontSize = 10.sp)
                    }
                }
                TextButton(
                    onClick = {
                        if (!resetArmed) {
                            resetArmed = true
                        } else {
                            resetArmed = false
                            onReset()
                        }
                    },
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        null,
                        tint = if (resetArmed) QberRed else QberDim,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (resetArmed) "Подтвердить сброс" else "Сбросить настройки",
                        color = if (resetArmed) QberRed else QberDim,
                        fontSize = 10.sp,
                    )
                }
                if (resetArmed) {
                    Text(
                        "Повторное нажатие вернёт MTU, DNS, IPv6, TUN, маршрутизацию и пинг к значениям по умолчанию.",
                        color = QberAmber,
                        fontSize = 8.5.sp,
                        lineHeight = 12.sp,
                    )
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SectionTitle("Аккаунт", "Сессия и сервер")
                KeyValueRow("Email", state.email.ifBlank { "—" })
                KeyValueRow("Сервер API", state.settings.serverUrl)
                KeyValueRow("Версия", state.version)
                KeyValueRow("Платформа", "Android · sing-box")
                KeyValueRow(
                    "HWID",
                    state.hwid.take(8).ifBlank { "—" } + "…",
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(QberRed.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onLogout)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Logout, null, tint = QberRed)
                    Spacer(Modifier.width(7.dp))
                    Text("Выйти из аккаунта", color = QberRed, fontSize = 12.sp)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(QberSurfaceHigh.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Info, null, tint = QberDim)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "QberNet Android ${state.version}",
                    color = QberText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Отдельный репозиторий Qberrion/QberNet-Android · GPL-компоненты в notices",
                    color = QberDim,
                    fontSize = 8.sp,
                )
            }
            IconButton(onClick = onCheckUpdates) {
                Icon(Icons.Rounded.OpenInNew, null, tint = QberDim, modifier = Modifier.size(16.dp))
            }
        }

        Text(
            text = "Параметры соединения применяются после переподключения VPN. " +
                "Split tunneling и метод пинга сохраняются сразу.",
            color = QberDim,
            fontSize = 9.sp,
            lineHeight = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SaveButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(46.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = QberPrimary,
            contentColor = Color.White,
        ),
    ) {
        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Сохранить", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SplitTunnelCard(
    settings: AppSettings,
    onModeChange: (SplitMode) -> Unit,
    onOpenApps: () -> Unit,
) {
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(
                title = "Раздельное туннелирование",
                subtitle = "Какие приложения используют VPN",
            )
            Text(
                "Сам QberNet всегда остаётся вне туннеля, чтобы аккаунт и подписка работали стабильно.",
                color = QberDim,
                fontSize = 9.sp,
                lineHeight = 13.sp,
            )
            Segmented(
                options = listOf(
                    SplitMode.Off to "Выкл",
                    SplitMode.Exclude to "Исключить",
                    SplitMode.Include to "Только",
                ),
                selected = settings.splitMode,
                onSelect = onModeChange,
            )
            Text(
                when (settings.splitMode) {
                    SplitMode.Off -> "Все приложения идут через VPN."
                    SplitMode.Exclude -> "Выбранные приложения идут напрямую, остальные — через VPN."
                    SplitMode.Include -> "Через VPN идут только выбранные приложения."
                },
                color = QberDim,
                fontSize = 9.sp,
            )
            if (settings.splitMode != SplitMode.Off) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(QberSurfaceHigh.copy(alpha = 0.55f))
                        .clickable(onClick = onOpenApps)
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Apps, null, tint = QberSecondary)
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Приложения", color = QberText, fontSize = 11.5.sp)
                        Text(
                            if (settings.splitApps.isEmpty()) {
                                "Ничего не выбрано"
                            } else {
                                "${settings.splitApps.size} выбрано"
                            },
                            color = QberDim,
                            fontSize = 9.sp,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = QberDim)
                }
                if (settings.splitMode == SplitMode.Include && settings.splitApps.isEmpty()) {
                    Text(
                        "Выберите хотя бы одно приложение: пока список пуст, VPN охватывает только сам QberNet.",
                        color = QberAmber,
                        fontSize = 8.5.sp,
                        lineHeight = 12.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = QberText, fontSize = 11.5.sp)
            Text(subtitle, color = QberDim, fontSize = 9.sp, lineHeight = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = QberPrimary,
                uncheckedThumbColor = QberDim,
                uncheckedTrackColor = QberSurfaceHigh,
            ),
        )
    }
}

@Composable
private fun settingsFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = QberSecondary,
    unfocusedBorderColor = QberSurfaceHigh,
    focusedLabelColor = QberSecondary,
    unfocusedLabelColor = QberDim,
    focusedTextColor = QberText,
    unfocusedTextColor = QberText,
    cursorColor = QberSecondary,
)
