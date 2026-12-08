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
import androidx.compose.material.icons.rounded.Delete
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
import ru.qbernet.mobile.xray.HappRouting
import ru.qbernet.mobile.xray.RoutingProfile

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
    var fragmentPackets by rememberSaveable { mutableStateOf(state.settings.fragmentPackets) }
    var fragmentSize by rememberSaveable { mutableStateOf(state.settings.fragmentSize) }
    var fragmentInterval by rememberSaveable { mutableStateOf(state.settings.fragmentInterval) }
    var fragmentMaxSplit by rememberSaveable { mutableStateOf(state.settings.fragmentMaxSplit) }
    var noise by rememberSaveable { mutableStateOf(state.settings.noise) }
    var noiseType by rememberSaveable { mutableStateOf(state.settings.noiseType) }
    var noisePacket by rememberSaveable { mutableStateOf(state.settings.noisePacket) }
    var noiseDelay by rememberSaveable { mutableStateOf(state.settings.noiseDelay) }
    var muxXudp by rememberSaveable { mutableStateOf(state.settings.muxXudpConcurrency.toString()) }
    var muxQuic by rememberSaveable { mutableStateOf(state.settings.muxQuic) }
    var pingUrl by rememberSaveable { mutableStateOf(state.settings.pingUrl) }
    var pingTimeout by rememberSaveable { mutableStateOf(state.settings.pingTimeout.toString()) }
    var autoUpdate by rememberSaveable { mutableStateOf(state.settings.autoUpdate) }
    var autostart by rememberSaveable { mutableStateOf(state.settings.autostart) }
    var notifications by rememberSaveable { mutableStateOf(state.settings.notifications) }
    var dnsStrategy by rememberSaveable { mutableStateOf(state.settings.dnsStrategy) }
    var routingImport by rememberSaveable { mutableStateOf("") }
    var routingError by rememberSaveable { mutableStateOf<String?>(null) }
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
        state.settings.fragmentPackets,
        state.settings.fragmentSize,
        state.settings.fragmentInterval,
        state.settings.fragmentMaxSplit,
        state.settings.noise,
        state.settings.noiseType,
        state.settings.noisePacket,
        state.settings.noiseDelay,
        state.settings.muxXudpConcurrency,
        state.settings.muxQuic,
        state.settings.pingUrl,
        state.settings.pingTimeout,
        state.settings.autoUpdate,
        state.settings.autostart,
        state.settings.notifications,
        state.settings.dnsStrategy,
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
        fragmentPackets = state.settings.fragmentPackets
        fragmentSize = state.settings.fragmentSize
        fragmentInterval = state.settings.fragmentInterval
        fragmentMaxSplit = state.settings.fragmentMaxSplit
        noise = state.settings.noise
        noiseType = state.settings.noiseType
        noisePacket = state.settings.noisePacket
        noiseDelay = state.settings.noiseDelay
        muxXudp = state.settings.muxXudpConcurrency.toString()
        muxQuic = state.settings.muxQuic
        pingUrl = state.settings.pingUrl
        pingTimeout = state.settings.pingTimeout.toString()
        autoUpdate = state.settings.autoUpdate
        autostart = state.settings.autostart
        notifications = state.settings.notifications
        dnsStrategy = state.settings.dnsStrategy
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
        muxXudpConcurrency = muxXudp.toIntOrNull()?.coerceIn(-1, 1024)
            ?: state.settings.muxXudpConcurrency,
        muxQuic = muxQuic,
        fragment = fragment,
        fragmentPackets = fragmentPackets.trim().ifBlank { "tlshello" },
        fragmentSize = fragmentSize.trim().ifBlank { "100-200" },
        fragmentInterval = fragmentInterval.trim().ifBlank { "10-20" },
        fragmentMaxSplit = fragmentMaxSplit.trim().ifBlank { "3-6" },
        fragmentFallbackDelay = fragmentDelay.trim().ifBlank { "500ms" },
        noise = noise,
        noiseType = noiseType,
        noisePacket = noisePacket.trim().ifBlank { "50-150" },
        noiseDelay = noiseDelay.trim().ifBlank { "10-50" },
        pingUrl = pingUrl.trim().ifBlank { "https://cp.cloudflare.com/generate_204" },
        pingTimeout = pingTimeout.toIntOrNull()?.coerceIn(2, 60) ?: state.settings.pingTimeout,
        autoUpdate = autoUpdate,
        autostart = autostart,
        notifications = notifications,
        dnsStrategy = dnsStrategy,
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
                SectionTitle(
                    "Движок туннеля",
                    "Единый Xray-core: VLESS, VMess, Trojan, Hysteria2, Shadowsocks, WireGuard",
                )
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
                        Text("Xray-core 26.12", color = QberText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "VLESS · VMess · Trojan · Hysteria2 · Shadowsocks · WireGuard",
                            color = QberDim,
                            fontSize = 8.5.sp,
                        )
                    }
                }
                Text(
                    "Единый движок Xray-core. TUIC пока не поддерживается; WARP — через WireGuard outbound.",
                    color = QberDim,
                    fontSize = 8.5.sp,
                    lineHeight = 12.sp,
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
                        PingMethod.Proxy -> "Каждый сервер проверяется через временное Xray-ядро. Показывает реальную доступность через прокси."
                    },
                    color = QberDim,
                    fontSize = 8.5.sp,
                    lineHeight = 12.sp,
                )
                OutlinedTextField(
                    value = pingUrl,
                    onValueChange = { pingUrl = it.take(160) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("URL проверки (2xx/204)", fontSize = 10.sp) },
                    placeholder = { Text("https://cp.cloudflare.com/generate_204", fontSize = 10.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = settingsFieldColors(),
                )
                OutlinedTextField(
                    value = pingTimeout,
                    onValueChange = { pingTimeout = it.filter(Char::isDigit).take(2) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Таймаут, сек (2–60)", fontSize = 10.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = settingsFieldColors(),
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
                    Text("DNS strategy", color = QberDim, fontSize = 9.sp)
                    val dnsStrategyUi = when (dnsStrategy) {
                        "ipv4", "prefer_ipv4", "ipv4_only" -> "ipv4"
                        "ipv6", "prefer_ipv6", "ipv6_only" -> "ipv6"
                        else -> "auto"
                    }
                    Segmented(
                        options = listOf(
                            "auto" to "auto",
                            "ipv4" to "IPv4",
                            "ipv6" to "IPv6",
                        ),
                        selected = dnsStrategyUi,
                        onSelect = { dnsStrategy = it },
                    )
                    SaveButton(onClick = { onSave(draft()) })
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
                        OutlinedTextField(
                            value = muxStreams,
                            onValueChange = { muxStreams = it.filter(Char::isDigit).take(3) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Одновременных потоков (1–256)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                        OutlinedTextField(
                            value = muxXudp,
                            onValueChange = { muxXudp = it.filter { ch -> ch.isDigit() || ch == '-' }.take(5) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("XUDP-соединений (-1 выкл, 0 без лимита)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                        Text("QUIC / UDP 443", color = QberDim, fontSize = 9.sp)
                        Segmented(
                            options = listOf(
                                "reject" to "reject",
                                "allow" to "allow",
                                "skip" to "skip",
                            ),
                            selected = muxQuic,
                            onSelect = { muxQuic = it },
                        )
                        Text(
                            "Xray использует smux; padding и выбор протокола mux недоступны.",
                            color = QberDim,
                            fontSize = 8.5.sp,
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
                            value = fragmentPackets,
                            onValueChange = { fragmentPackets = it.take(32) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Packets (tlshello или 1-3)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                        OutlinedTextField(
                            value = fragmentSize,
                            onValueChange = { fragmentSize = it.take(24) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Length (100-200)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                        OutlinedTextField(
                            value = fragmentInterval,
                            onValueChange = { fragmentInterval = it.take(24) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Interval, мс (10-20)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                        OutlinedTextField(
                            value = fragmentMaxSplit,
                            onValueChange = { fragmentMaxSplit = it.take(24) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Max split (3-6)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                    }
                    ToggleRow(
                        title = "Шум UDP",
                        subtitle = "Случайные UDP-пакеты перед реальным трафиком",
                        checked = noise,
                        onChange = { noise = it },
                    )
                    if (noise) {
                        Text("Тип шума", color = QberDim, fontSize = 9.sp)
                        Segmented(
                            options = listOf(
                                "rand" to "rand",
                                "str" to "str",
                                "hex" to "hex",
                                "base64" to "base64",
                            ),
                            selected = noiseType,
                            onSelect = { noiseType = it },
                        )
                        OutlinedTextField(
                            value = noisePacket,
                            onValueChange = { noisePacket = it.take(64) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Пакет / размер (rand: 50-150)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                        OutlinedTextField(
                            value = noiseDelay,
                            onValueChange = { noiseDelay = it.take(24) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Задержка, мс (10-50)", fontSize = 10.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsFieldColors(),
                        )
                    }
                    SaveButton(onClick = { onSave(draft()) })
                }
            }

            QCard {
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    val routingProfiles = HappRouting.parseProfiles(state.settings.routingProfiles)
                    val activeRouting = HappRouting.parseStored(state.settings.routingActive)
                    SectionTitle("Маршрутизация", "Пресеты и Happ-профили маршрутизации")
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

                    Text("Happ-профиль", color = QberDim, fontSize = 9.sp)
                    if (activeRouting != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    activeRouting.name,
                                    color = QberText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${activeRouting.source} · ${activeRouting.rules.size} правил · " +
                                        activeRouting.domainStrategy,
                                    color = QberDim,
                                    fontSize = 8.5.sp,
                                )
                            }
                            StatusPill("активен", QberGreen)
                        }
                        TextButton(
                            onClick = {
                                onSave(draft().copy(routingActive = ""))
                            },
                        ) {
                            Text("Отключить Happ-профиль", color = QberDim, fontSize = 10.sp)
                        }
                    }
                    OutlinedTextField(
                        value = routingImport,
                        onValueChange = {
                            routingImport = it
                            routingError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("happ://routing/... или Xray routing JSON", fontSize = 10.sp) },
                        placeholder = { Text("happ://routing/add/...", fontSize = 10.sp) },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        colors = settingsFieldColors(),
                    )
                    if (routingError != null) {
                        Text(routingError!!, color = QberRed, fontSize = 8.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                val parsed = HappRouting.parse(routingImport)
                                if (parsed == null) {
                                    routingError = "Не удалось распознать профиль"
                                } else {
                                    routingError = null
                                    val updated = routingProfiles
                                        .filterNot { it.name == parsed.name } + parsed
                                    routingImport = ""
                                    onSave(
                                        draft().copy(
                                            routingProfiles = HappRouting.encodeProfiles(updated),
                                            routingActive = HappRouting.toJson(parsed).toString(),
                                        ),
                                    )
                                }
                            },
                        ) {
                            Text("Импортировать", fontSize = 10.sp)
                        }
                        if (routingImport.isNotBlank()) {
                            TextButton(onClick = { routingImport = "" }) {
                                Text("Очистить", color = QberDim, fontSize = 10.sp)
                            }
                        }
                    }
                    routingProfiles.forEach { profile: RoutingProfile ->
                        val isActive = activeRouting?.name == profile.name
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    profile.name,
                                    color = if (isActive) QberGreen else QberText,
                                    fontSize = 10.5.sp,
                                )
                                Text(
                                    "${profile.source} · ${profile.rules.size} правил",
                                    color = QberDim,
                                    fontSize = 8.5.sp,
                                )
                            }
                            TextButton(
                                onClick = {
                                    onSave(
                                        draft().copy(
                                            routingActive = if (isActive) {
                                                ""
                                            } else {
                                                HappRouting.toJson(profile).toString()
                                            },
                                        ),
                                    )
                                },
                            ) {
                                Text(
                                    if (isActive) "Выкл" else "Включить",
                                    fontSize = 9.5.sp,
                                    color = if (isActive) QberDim else QberSecondary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    val updated = routingProfiles.filterNot {
                                        it.name == profile.name
                                    }
                                    onSave(
                                        draft().copy(
                                            routingProfiles = HappRouting.encodeProfiles(updated),
                                            routingActive = if (isActive) {
                                                ""
                                            } else {
                                                state.settings.routingActive
                                            },
                                        ),
                                    )
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Удалить профиль",
                                    tint = QberDim,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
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
                SectionTitle("Сервис", "Обновления, автозапуск и уведомления")
                ToggleRow(
                    title = "Автозапуск",
                    subtitle = "Запускать при загрузке телефона (нужно автоподключение)",
                    checked = autostart,
                    onChange = { autostart = it },
                )
                ToggleRow(
                    title = "Автообновление",
                    subtitle = "Проверять новые версии при запуске приложения",
                    checked = autoUpdate,
                    onChange = { autoUpdate = it },
                )
                ToggleRow(
                    title = "Живая статистика в уведомлении",
                    subtitle = "Показывать скорость и таймер в шторке",
                    checked = notifications,
                    onChange = { notifications = it },
                )
                SaveButton(onClick = { onSave(draft()) })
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
                KeyValueRow("Платформа", "Android · Xray-core")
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
