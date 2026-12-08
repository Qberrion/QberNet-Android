package ru.qbernet.xray

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private val incoming = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        incoming.value = intent?.dataString ?: intent?.getStringExtra("link")
        setContent {
            QberNetTheme {
                val viewModel: XrayViewModel = viewModel()
                val link by incoming.collectAsStateWithLifecycle()
                LaunchedEffect(link) {
                    link?.let {
                        viewModel.importText(it)
                        incoming.value = null
                    }
                }
                XrayRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incoming.value = intent.dataString ?: intent.getStringExtra("link")
    }
}

private enum class Tab(val label: String) {
    Home("Главная"),
    Profiles("Профили"),
    Routing("Routing"),
    Settings("Настройки"),
}

@Composable
private fun XrayRoot(viewModel: XrayViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var splitOpen by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.connect()
    }

    LaunchedEffect(state.notice, state.error) {
        val text = state.error ?: state.notice
        if (!text.isNullOrBlank()) {
            snackbar.showSnackbar(text)
            viewModel.clearNotice()
            viewModel.clearError()
        }
    }

    Scaffold(
        containerColor = QberBackground,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = QberSurface) {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = {
                            Icon(
                                when (item) {
                                    Tab.Home -> Icons.Rounded.Home
                                    Tab.Profiles -> Icons.Rounded.Layers
                                    Tab.Routing -> Icons.Rounded.Router
                                    Tab.Settings -> Icons.Rounded.Settings
                                },
                                contentDescription = item.label,
                            )
                        },
                        label = { Text(item.label, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = QberSecondary,
                            selectedTextColor = QberSecondary,
                            indicatorColor = QberPrimary.copy(alpha = 0.18f),
                            unselectedIconColor = QberDim,
                            unselectedTextColor = QberDim,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (tab) {
                Tab.Home -> HomeScreen(
                    state = state,
                    onConnect = {
                        val intent = viewModel.prepareVpn()
                        if (intent != null) vpnLauncher.launch(intent) else viewModel.connect()
                    },
                    onDisconnect = viewModel::disconnect,
                    onOpenProfiles = { tab = Tab.Profiles },
                )
                Tab.Profiles -> ProfilesScreen(
                    state = state,
                    onSelect = viewModel::select,
                    onRemove = viewModel::remove,
                    onImportText = viewModel::importText,
                    onImportUrl = viewModel::importUrl,
                )
                Tab.Routing -> RoutingScreen(
                    state = state,
                    onPreset = viewModel::setRoutingPreset,
                    onCustom = viewModel::setCustomRouting,
                )
                Tab.Settings -> SettingsScreen(
                    state = state,
                    onSave = viewModel::saveSettings,
                    onSplitMode = viewModel::setSplitMode,
                    onOpenApps = {
                        viewModel.loadApps()
                        splitOpen = true
                    },
                )
            }
        }
    }

    if (splitOpen) {
        AppPickerDialog(
            state = state,
            onApply = {
                viewModel.setSplitApps(it)
                splitOpen = false
            },
            onClose = { splitOpen = false },
        )
    }
}

@Composable
private fun AppPickerDialog(
    state: XrayUiState,
    onApply: (Set<String>) -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selected by remember(state.settings.splitApps) {
        mutableStateOf(state.settings.splitApps)
    }
    val filtered = state.apps.filter { app ->
        query.isBlank() ||
            app.label.contains(query, ignoreCase = true) ||
            app.packageName.contains(query, ignoreCase = true)
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = QberSurfaceHigh,
        title = { Text("Приложения", color = QberText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QField(query, { query = it }, "Поиск по названию или пакету")
                Text(
                    "${selected.size} выбрано · ${state.apps.size} всего",
                    color = QberDim,
                    fontSize = 9.sp,
                )
                if (state.appsLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = QberSecondary,
                        strokeWidth = 2.dp,
                    )
                }
                LazyColumn(modifier = Modifier.height(400.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (app.packageName in selected) {
                                        selected - app.packageName
                                    } else {
                                        selected + app.packageName
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = app.packageName in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) {
                                        selected + app.packageName
                                    } else {
                                        selected - app.packageName
                                    }
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    app.label,
                                    color = QberText,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    app.packageName,
                                    color = QberDim,
                                    fontSize = 8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(selected) }) { Text("Готово") }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("Отмена") }
        },
    )
}

@Composable
private fun HomeScreen(
    state: XrayUiState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenProfiles: () -> Unit,
) {
    val connected = state.status == XrayStatus.Connected
    val busy = state.status == XrayStatus.Starting
    val profile = state.profiles.firstOrNull { it.id == state.selectedId }
        ?: state.profiles.firstOrNull()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "xray stack",
            title = "QberNet Xray",
            subtitle = "Xray-core · Happ/INCY routing · нативный TUN",
        )

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            when (state.status) {
                                XrayStatus.Connected -> "Соединение активно"
                                XrayStatus.Starting -> "Подключение…"
                                XrayStatus.Error -> "Ошибка"
                                XrayStatus.Stopped -> "Соединение выключено"
                            },
                            color = QberText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            when (state.status) {
                                XrayStatus.Connected -> "Трафик идёт через Xray"
                                XrayStatus.Starting -> "Поднимаем TUN и ядро"
                                XrayStatus.Error -> state.error ?: "Проверьте профиль"
                                XrayStatus.Stopped -> "Добавьте профиль и подключитесь"
                            },
                            color = QberDim,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    StatusPill(
                        text = when (state.status) {
                            XrayStatus.Connected -> "online"
                            XrayStatus.Starting -> "starting"
                            XrayStatus.Error -> "error"
                            XrayStatus.Stopped -> "off"
                        },
                        color = when (state.status) {
                            XrayStatus.Connected -> QberGreen
                            XrayStatus.Starting -> QberSecondary
                            XrayStatus.Error -> QberRed
                            XrayStatus.Stopped -> QberDim
                        },
                    )
                }

                Button(
                    onClick = { if (connected) onDisconnect() else onConnect() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (connected) QberRed else QberPrimary,
                        contentColor = Color.White,
                    ),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Power, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (connected) "Отключить" else "Подключить",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            profile?.name ?: "Профиль не выбран",
                            color = QberText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            profile?.let { "${it.protocol} · ${it.host}:${it.port}" }
                                ?: "Добавьте ссылку vless/vmess/trojan/ss",
                            color = QberDim,
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = onOpenProfiles) {
                        Text("Профили", fontSize = 10.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("↑", formatBytes(state.trafficUp), Modifier.weight(1f))
                    Stat("↓", formatBytes(state.trafficDown), Modifier.weight(1f))
                    Stat("core", state.version.ifBlank { "Xray" }, Modifier.weight(1f))
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Маршрутизация", state.routingSummary)
                Text(
                    "Пресеты Global/RU и импорт Happ/INCY routing-ссылок. " +
                        "Правила уходят прямо в Xray routing.",
                    color = QberDim,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(QberSurfaceHigh, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, color = QberDim, fontSize = 8.sp)
        Text(value, color = QberText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProfilesScreen(
    state: XrayUiState,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onImportText: (String) -> Unit,
    onImportUrl: (String) -> Unit,
) {
    var importOpen by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f)) {
                ScreenHeader(
                    eyebrow = "profiles",
                    title = "Профили",
                    subtitle = "Ссылки, JSON и подписки. Один профиль активен.",
                )
            }
            IconButton(onClick = { importOpen = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Добавить", tint = QberSecondary)
            }
        }

        if (state.profiles.isEmpty()) {
            QCard {
                Text(
                    "Профилей пока нет. Добавьте vless://, vmess://, trojan://, ss://, " +
                        "Xray JSON или ссылку на подписку.",
                    color = QberDim,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.profiles, key = { it.id }) { profile ->
                    val active = profile.id == state.selectedId
                    QCard(
                        modifier = Modifier.clickable { onSelect(profile.id) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    profile.name,
                                    color = QberText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${profile.protocol} · ${profile.host}:${profile.port}",
                                    color = QberDim,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (active) StatusPill("active", QberGreen)
                            IconButton(onClick = { onRemove(profile.id) }) {
                                Icon(Icons.Rounded.Delete, null, tint = QberDim)
                            }
                        }
                    }
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Добавить", "Текст, ссылка или URL подписки")
                QField(text, { text = it }, "Ссылка / JSON / Happ routing", minLines = 2)
                Button(
                    onClick = {
                        onImportText(text)
                        text = ""
                        importOpen = false
                    },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Добавить текст", fontSize = 11.sp) }
                QField(url, { url = it }, "URL подписки")
                Button(
                    onClick = {
                        onImportUrl(url)
                        url = ""
                        importOpen = false
                    },
                    enabled = url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QberSurfaceHigh,
                        contentColor = QberText,
                    ),
                ) { Text("Загрузить URL", fontSize = 11.sp) }
            }
        }
    }

    if (importOpen) {
        AlertDialog(
            onDismissRequest = { importOpen = false },
            containerColor = QberSurfaceHigh,
            title = { Text("Новый профиль", color = QberText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QField(text, { text = it }, "Ссылка / JSON", minLines = 2)
                    QField(url, { url = it }, "URL подписки")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (text.isNotBlank()) onImportText(text)
                        if (url.isNotBlank()) onImportUrl(url)
                        text = ""
                        url = ""
                        importOpen = false
                    },
                ) { Text("Импортировать") }
            },
            dismissButton = {
                TextButton(onClick = { importOpen = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun RoutingScreen(
    state: XrayUiState,
    onPreset: (String) -> Unit,
    onCustom: (String) -> Unit,
) {
    var custom by rememberSaveable { mutableStateOf(state.settings.customRouting) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "routing",
            title = "Маршрутизация",
            subtitle = "Happ/INCY-совместимые профили и простые пресеты.",
        )
        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Пресет", state.routingSummary)
                Segmented(
                    options = listOf(
                        "global" to "Global",
                        "ru" to "RU напрямую",
                        "custom" to "Custom",
                    ),
                    selected = state.settings.routingPreset,
                    onSelect = onPreset,
                )
                Text(
                    when (state.settings.routingPreset) {
                        "ru" -> "Российские домены и IP идут напрямую, остальное — через Xray."
                        "custom" -> "Используется импортированный Happ/INCY/Xray routing."
                        else -> "Весь трафик идёт через выбранный профиль."
                    },
                    color = QberDim,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
            }
        }
        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(
                    "Custom routing",
                    "happ://routing/onadd/…, incy://routing/onadd/…, JSON или base64",
                )
                QField(custom, { custom = it }, "Routing-ссылка или JSON", minLines = 3)
                Button(
                    onClick = { onCustom(custom) },
                    enabled = custom.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Применить routing", fontSize = 11.sp) }
                Text(
                    "Поддерживаются поля Happ: GlobalProxy, RouteOrder, ProxySites/ProxyIp, " +
                        "DirectSites/DirectIp, BlockSites/BlockIp, DomainStrategy. " +
                        "Xray routing JSON тоже принимается.",
                    color = QberDim,
                    fontSize = 8.5.sp,
                    lineHeight = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    state: XrayUiState,
    onSave: (XraySettings) -> Unit,
    onSplitMode: (String) -> Unit,
    onOpenApps: () -> Unit,
) {
    var mtu by rememberSaveable { mutableStateOf(state.settings.mtu.toString()) }
    var dns by rememberSaveable { mutableStateOf(state.settings.dns) }
    var ipv6 by rememberSaveable { mutableStateOf(state.settings.ipv6) }
    var fragment by rememberSaveable { mutableStateOf(state.settings.fragment) }
    var mux by rememberSaveable { mutableStateOf(state.settings.mux) }
    var muxConcurrency by rememberSaveable {
        mutableStateOf(state.settings.muxConcurrency.toString())
    }

    LaunchedEffect(state.settings) {
        mtu = state.settings.mtu.toString()
        dns = state.settings.dns
        ipv6 = state.settings.ipv6
        fragment = state.settings.fragment
        mux = state.settings.mux
        muxConcurrency = state.settings.muxConcurrency.toString()
    }

    fun draft() = state.settings.copy(
        mtu = mtu.toIntOrNull()?.coerceIn(1280, 9000) ?: state.settings.mtu,
        dns = dns.trim().ifBlank { "https://1.1.1.1/dns-query" },
        ipv6 = ipv6,
        fragment = fragment,
        mux = mux,
        muxConcurrency = muxConcurrency.toIntOrNull()?.coerceIn(1, 128)
            ?: state.settings.muxConcurrency,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "settings",
            title = "Настройки",
            subtitle = "TUN, DNS, mux и фрагментация Xray.",
        )
        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Туннель", "Применяется при следующем подключении")
                QField(mtu, { mtu = it.filter(Char::isDigit).take(4) }, "MTU (1280–9000)")
                QField(dns, { dns = it }, "DNS (DoH/DoT/IP)")
                ToggleRow(
                    "IPv6",
                    "Добавлять IPv6-адрес и маршрут в TUN",
                    ipv6,
                    { ipv6 = it },
                )
                ToggleRow(
                    "Фрагментация TLS",
                    "Xray finalmask: дробить TLS ClientHello",
                    fragment,
                    { fragment = it },
                )
                ToggleRow(
                    "Mux",
                    "Мультиплексирование Xray для proxy-outbound",
                    mux,
                    { mux = it },
                )
                if (mux) {
                    QField(
                        muxConcurrency,
                        { muxConcurrency = it.filter(Char::isDigit).take(3) },
                        "Mux concurrency",
                    )
                }
                Button(
                    onClick = { onSave(draft()) },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Сохранить", fontSize = 11.sp) }
            }
        }
        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(
                    "Split tunneling",
                    "Какие приложения используют VPN. Сам QberNet всегда вне туннеля.",
                )
                Segmented(
                    options = listOf(
                        "off" to "Выкл",
                        "exclude" to "Исключить",
                        "include" to "Только",
                    ),
                    selected = state.settings.splitMode,
                    onSelect = onSplitMode,
                )
                Text(
                    when (state.settings.splitMode) {
                        "exclude" -> "Выбранные приложения идут напрямую, остальные — через VPN."
                        "include" -> "Через VPN идут только выбранные приложения."
                        else -> "Все приложения идут через VPN."
                    },
                    color = QberDim,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
                if (state.settings.splitMode != "off") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(QberSurfaceHigh, RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenApps)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Приложения", color = QberText, fontSize = 11.5.sp)
                            Text(
                                if (state.settings.splitApps.isEmpty()) {
                                    "Ничего не выбрано"
                                } else {
                                    "${state.settings.splitApps.size} выбрано"
                                },
                                color = QberDim,
                                fontSize = 9.sp,
                            )
                        }
                        Text("Выбрать", color = QberSecondary, fontSize = 10.sp)
                    }
                }
            }
        }
        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SectionTitle("О стеке", "Новый движок")
                KeyValue("Core", "Xray via AndroidLibXrayLite")
                KeyValue("Версия ядра", state.version.ifBlank { "26.12.2" })
                KeyValue("TUN", "VpnService + Xray TUN fd")
                KeyValue("Routing", "Happ / INCY / Xray JSON")
                KeyValue(
                    "Split tunneling",
                    when (state.settings.splitMode) {
                        "exclude" -> "Exclude · ${state.settings.splitApps.size} прил."
                        "include" -> "Include · ${state.settings.splitApps.size} прил."
                        else -> "Off"
                    },
                )
                Text(
                    "Kill switch: системный Always-on VPN + Block connections without VPN. " +
                        "В приложении отдельного блокировщика пока нет.",
                    color = QberDim,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
            }
        }
    }
}
