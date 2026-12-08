package ru.qbernet.mobile.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.SUBSCRIPTION_BEDOLAGA
import ru.qbernet.mobile.data.SubscriptionSource
import ru.qbernet.mobile.data.SubscriptionSourceInfo
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.data.WarpUi
import ru.qbernet.mobile.ui.components.EmptyState
import ru.qbernet.mobile.ui.components.ProtocolBadge
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.StatusPill
import ru.qbernet.mobile.ui.components.formatDateTime
import ru.qbernet.mobile.ui.components.formatTraffic
import ru.qbernet.mobile.ui.components.pluralRu
import ru.qbernet.mobile.ui.theme.QberAmber
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@Composable
fun SubscriptionsScreen(
    state: UiState,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRefreshSource: (String) -> Unit,
    onImportUrl: (String, String) -> Unit,
    onImportContent: (String, String) -> Unit,
    onSync: () -> Unit,
    onOpenAccount: () -> Unit,
    onWarpRegister: () -> Unit,
    onWarpConnect: () -> Unit,
    onWarpDisconnect: () -> Unit,
    onWarpLicense: (String) -> Unit,
    onWarpChainChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var importOpen by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var warpLicense by rememberSaveable { mutableStateOf("") }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: error("Пустой файл")
            val fallback = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringBeforeLast('.')
                ?.takeIf { it.isNotBlank() }
                ?: "Локальный профиль"
            onImportContent(text, fallback)
            importOpen = false
        }.onFailure {
            Toast.makeText(context, it.message ?: "Не удалось прочитать файл", Toast.LENGTH_SHORT).show()
        }
    }

    val active = state.subscriptions.firstOrNull { it.id == state.activeSubscriptionId }
    val totalServers = state.subscriptions.sumOf { it.serverCount }
    val subscription = state.subscription

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            eyebrow = "источники конфигураций",
            title = "Подписки",
            subtitle = "QberNet и внешние профили. Активна всегда одна.",
            actions = {
                IconButton(onClick = onSync, enabled = !state.syncing) {
                    if (state.syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            color = QberSecondary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = QberDim)
                    }
                }
                IconButton(onClick = { importOpen = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Добавить", tint = QberSecondary)
                }
            },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SummaryPill(
                icon = Icons.Rounded.Layers,
                text = pluralRu(state.subscriptions.size, "источник", "источника", "источников"),
                modifier = Modifier.weight(1f),
            )
            SummaryPill(
                icon = Icons.Rounded.Dns,
                text = pluralRu(totalServers, "сервер", "сервера", "серверов"),
                modifier = Modifier.weight(1f),
            )
            SummaryPill(
                icon = Icons.Rounded.VerifiedUser,
                text = "одна активна",
                modifier = Modifier.weight(1f),
            )
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "ИСПОЛЬЗУЕТСЯ СЕЙЧАС",
                            color = QberSecondary,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                        )
                        Text(
                            active?.name ?: "Нет активной подписки",
                            color = QberText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    StatusPill(
                        text = if (active != null) "active" else "none",
                        color = if (active != null) QberGreen else QberDim,
                    )
                }
                Text(
                    text = if (active != null) {
                        "Формат ${active.format} · ${pluralRu(active.serverCount, "сервер", "сервера", "серверов")} · " +
                            "обновлено ${formatDateTime(active.updatedAt)}"
                    } else {
                        "Добавьте источник, чтобы выбрать сервер."
                    },
                    color = QberDim,
                    fontSize = 9.5.sp,
                    lineHeight = 14.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (subscription != null) {
                        ActiveFact(
                            label = "Осталось",
                            value = if (subscription.daysLeft > 9999) "∞" else "${subscription.daysLeft} дн.",
                            modifier = Modifier.weight(1f),
                        )
                        ActiveFact(
                            label = "Трафик",
                            value = formatTraffic(
                                subscription.trafficUsedGb,
                                subscription.trafficLimitGb,
                            ),
                            modifier = Modifier.weight(1.4f),
                        )
                        ActiveFact(
                            label = "Устройства",
                            value = subscription.deviceLimit.takeIf { it > 0 }?.toString() ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSync,
                        enabled = !state.syncing,
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QberPrimary,
                            contentColor = Color.White,
                        ),
                    ) {
                        if (state.syncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Обновить", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val link = active?.url
                            if (link.isNullOrBlank()) {
                                Toast.makeText(context, "У источника нет ссылки", Toast.LENGTH_SHORT).show()
                            } else {
                                clipboard.setText(AnnotatedString(link))
                                Toast.makeText(context, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QberSurfaceHigh,
                            contentColor = QberText,
                        ),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ссылка", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        WarpCard(
            warp = state.warp,
            chain = state.settings.warpChain,
            active = state.tunnelKind == ru.qbernet.mobile.data.TunnelKind.Warp &&
                state.vpnStatus == ru.qbernet.mobile.vpn.VpnStatus.Connected,
            license = warpLicense,
            onLicenseChange = { warpLicense = it },
            onRegister = onWarpRegister,
            onConnect = onWarpConnect,
            onDisconnect = onWarpDisconnect,
            onLicense = {
                onWarpLicense(warpLicense)
                warpLicense = ""
            },
            onChainChange = onWarpChainChange,
        )

        SectionLabel("Все источники", "Активна всегда одна")
        if (state.subscriptions.isEmpty()) {
            QCard {
                EmptyState(
                    icon = Icons.Rounded.Layers,
                    title = "Источников пока нет",
                    subtitle = "Добавьте ссылку или локальный JSON-профиль sing-box.",
                )
            }
        } else {
            state.subscriptions.forEach { source ->
                SourceCard(
                    source = source,
                    active = source.id == state.activeSubscriptionId,
                    syncing = state.syncing,
                    onActivate = { onActivate(source.id) },
                    onRefresh = { onRefreshSource(source.id) },
                    onDelete = { onDelete(source.id) },
                    onCopy = {
                        val link = source.url
                        if (link.isNullOrBlank()) {
                            Toast.makeText(context, "У источника нет ссылки", Toast.LENGTH_SHORT).show()
                        } else {
                            clipboard.setText(AnnotatedString(link))
                            Toast.makeText(context, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }

        AddSourceCard(onClick = { importOpen = true })

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    "Поддерживаемые форматы",
                    color = QberText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Поддерживаются sing-box JSON, Clash YAML, Xray JSON и списки ссылок: " +
                        "vless, vmess, trojan, ss, hysteria2, tuic. Формат определяется " +
                        "автоматически и конвертируется в sing-box.",
                    color = QberDim,
                    fontSize = 9.5.sp,
                    lineHeight = 14.sp,
                )
                FormatRow("sing-box", "Нативный JSON конфиг · рекомендуется", QberSecondary)
                FormatRow("Clash / mihomo", "YAML с блоком proxies · конвертируется", QberSecondary)
                FormatRow("Xray JSON", "Config или массив профилей · конвертируется", QberSecondary)
                FormatRow("Ссылки", "vless / vmess / trojan / ss / hysteria2 / tuic", QberAmber)
                FormatRow("QberNet", "Подписка из кабинета · автообновление", QberGreen)
            }
        }

        Text(
            text = "Активная подписка определяет список серверов и конфиг VPN. " +
                "Аккаунт, баланс и тариф всегда берутся из кабинета QberNet.",
            color = QberDim,
            fontSize = 9.sp,
            lineHeight = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }

    if (importOpen) {
        AlertDialog(
            onDismissRequest = { importOpen = false },
            containerColor = QberSurfaceHigh,
            title = { Text("Новая подписка", color = QberText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Ссылка на подписку любого поддерживаемого формата или локальный файл.",
                        color = QberDim,
                        fontSize = 10.sp,
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL подписки", fontSize = 10.sp) },
                        placeholder = { Text("https://sub.example.com/abc", fontSize = 10.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = importFieldColors(),
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Название (необязательно)", fontSize = 10.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = importFieldColors(),
                    )
                    TextButton(onClick = { filePicker.launch(arrayOf("application/json", "text/plain", "application/yaml", "*/*")) }) {
                        Icon(Icons.Rounded.FileOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Выбрать файл", fontSize = 10.sp)
                    }
                    Text(
                        "Поддерживаются sing-box JSON, Clash YAML, Xray JSON и списки ссылок.",
                        color = QberDim,
                        fontSize = 8.5.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (url.isNotBlank()) {
                            onImportUrl(url, name)
                            importOpen = false
                            url = ""
                            name = ""
                        }
                    },
                    enabled = url.isNotBlank(),
                ) {
                    Text("Импортировать", fontSize = 11.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { importOpen = false }) {
                    Text("Отмена", fontSize = 11.sp)
                }
            },
        )
    }
}

@Composable
private fun WarpCard(
    warp: WarpUi,
    chain: Boolean,
    active: Boolean,
    license: String,
    onLicenseChange: (String) -> Unit,
    onRegister: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onLicense: () -> Unit,
    onChainChange: (Boolean) -> Unit,
) {
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(QberAmber.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Cloud, null, tint = QberAmber, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Cloudflare WARP",
                        color = QberText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (warp.registered) {
                            "Аккаунт: ${warp.accountType.ifBlank { "free" }}"
                        } else {
                            "Бесплатный WireGuard-профиль Cloudflare"
                        },
                        color = QberDim,
                        fontSize = 9.sp,
                    )
                }
                StatusPill(
                    text = if (active) "active" else if (warp.registered) "ready" else "new",
                    color = if (active) QberGreen else if (warp.registered) QberSecondary else QberDim,
                )
            }
            Text(
                if (warp.registered) {
                    "Endpoint ${warp.endpoint} · ${warp.address}"
                } else {
                    "Регистрация бесплатная и автоматическая. Если Cloudflare недоступен — " +
                        "включите VPN-сервер и повторите."
                },
                color = QberDim,
                fontSize = 9.sp,
                lineHeight = 13.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("WARP через VPN-сервер", color = QberText, fontSize = 11.5.sp)
                    Text(
                        "Сначала подключение к выбранному серверу, затем WARP. Обход блокировок Cloudflare.",
                        color = QberDim,
                        fontSize = 8.5.sp,
                        lineHeight = 12.sp,
                    )
                }
                Switch(
                    checked = chain,
                    onCheckedChange = onChainChange,
                    enabled = warp.registered && !warp.busy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = QberPrimary,
                        uncheckedThumbColor = QberDim,
                        uncheckedTrackColor = QberSurfaceHigh,
                    ),
                )
            }
            if (warp.registered) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = license,
                        onValueChange = onLicenseChange,
                        modifier = Modifier.weight(1f),
                        label = { Text("WARP+ ключ (необязательно)", fontSize = 9.5.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = importFieldColors(),
                    )
                    TextButton(
                        onClick = onLicense,
                        enabled = license.isNotBlank() && !warp.busy,
                    ) {
                        Text("Активировать", fontSize = 10.sp)
                    }
                }
            }
            Button(
                onClick = when {
                    !warp.registered -> onRegister
                    active -> onDisconnect
                    else -> onConnect
                },
                enabled = !warp.busy,
                modifier = Modifier.fillMaxWidth().height(42.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        !warp.registered -> QberPrimary
                        active -> QberRed.copy(alpha = 0.85f)
                        else -> QberPrimary
                    },
                    contentColor = Color.White,
                ),
            ) {
                if (warp.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        if (active) Icons.Rounded.Power else Icons.Rounded.Cloud,
                        null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        !warp.registered -> "Зарегистрировать WARP"
                        active -> "Отключить WARP"
                        else -> "Подключить WARP"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SummaryPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, tint = QberSecondary, modifier = Modifier.size(14.dp))
        Text(text, color = QberDim, fontSize = 8.5.sp, maxLines = 1)
    }
}

@Composable
private fun ActiveFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(QberSurfaceHigh.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
    ) {
        Text(label, color = QberDim, fontSize = 8.sp)
        Text(value, color = QberText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SectionLabel(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = QberText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = QberDim, fontSize = 9.sp)
        }
    }
}

@Composable
private fun SourceCard(
    source: SubscriptionSourceInfo,
    active: Boolean,
    syncing: Boolean,
    onActivate: () -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
) {
    val sourceLabel = when (source.source) {
        SubscriptionSource.Bedolaga -> "QberNet"
        SubscriptionSource.Url -> "URL"
        SubscriptionSource.File -> "Файл"
    }
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(
                            if (active) QberPrimary.copy(alpha = 0.20f) else QberSurfaceHigh,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                ) {
                    Text(
                        sourceLabel,
                        color = if (active) QberSecondary else QberDim,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(6.dp))
                ProtocolBadge(source.format)
                Spacer(Modifier.weight(1f))
                if (active) {
                    StatusPill("active", QberGreen)
                }
            }
            Text(
                source.name,
                color = QberText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                source.url ?: "Локальный профиль",
                color = QberDim,
                fontSize = 8.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Серверы: ${source.serverCount}",
                    color = QberText,
                    fontSize = 9.sp,
                )
                Text(
                    "Обновлено: ${formatDateTime(source.updatedAt)}",
                    color = QberDim,
                    fontSize = 9.sp,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!active) {
                    Text(
                        "Сделать активной",
                        color = QberSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onActivate)
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                } else {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = QberGreen, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Активна", color = QberGreen, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (source.url != null) {
                    IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Link, null, tint = QberDim, modifier = Modifier.size(16.dp))
                    }
                }
                IconButton(onClick = onRefresh, enabled = !syncing, modifier = Modifier.size(30.dp)) {
                    if (syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = QberSecondary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, null, tint = QberDim, modifier = Modifier.size(16.dp))
                    }
                }
                if (source.id != SUBSCRIPTION_BEDOLAGA) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Delete, null, tint = QberRed, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSourceCard(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(QberPrimary.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(QberPrimary.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, null, tint = QberSecondary)
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Добавить источник", color = QberText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("URL подписки или локальный JSON", color = QberDim, fontSize = 9.sp)
        }
        Icon(Icons.Rounded.Link, null, tint = QberDim, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun FormatRow(title: String, subtitle: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Description, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = QberText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = QberDim, fontSize = 8.5.sp)
        }
    }
}

@Composable
private fun importFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = QberSecondary,
    unfocusedBorderColor = QberSurfaceHigh,
    focusedLabelColor = QberSecondary,
    unfocusedLabelColor = QberDim,
    focusedTextColor = QberText,
    unfocusedTextColor = QberText,
    cursorColor = QberSecondary,
)
