package ru.qbernet.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.SplitMode
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.theme.QberAmber
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@Composable
fun SettingsScreen(
    state: UiState,
    onSave: (AppSettings) -> Unit,
    onLogout: () -> Unit,
    onCheckUpdates: () -> Unit,
    onSplitModeChange: (SplitMode) -> Unit,
    onOpenSplitApps: () -> Unit,
) {
    var mtu by rememberSaveable { mutableStateOf(state.settings.mtu.toString()) }
    var dns by rememberSaveable { mutableStateOf(state.settings.dns) }
    var ipv6 by rememberSaveable { mutableStateOf(state.settings.ipv6) }
    var allowLan by rememberSaveable { mutableStateOf(state.settings.allowLan) }
    var autoConnect by rememberSaveable { mutableStateOf(state.settings.autoConnect) }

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
            subtitle = "Параметры соединения применяются после переподключения VPN.",
        )

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Соединение",
                    color = QberText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = mtu,
                    onValueChange = { mtu = it.filter(Char::isDigit).take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("MTU (1200–9000)", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = settingsFieldColors(),
                )
                OutlinedTextField(
                    value = dns,
                    onValueChange = { dns = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("DNS override (пусто — из подписки)", fontSize = 11.sp) },
                    placeholder = { Text("https://1.1.1.1/dns-query", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = settingsFieldColors(),
                )
                ToggleRow(
                    title = "IPv6",
                    subtitle = "Добавлять IPv6-адрес и маршрут в TUN",
                    checked = ipv6,
                    onChange = { ipv6 = it },
                )
                ToggleRow(
                    title = "Разрешить обход VPN",
                    subtitle = "Полезно для локальной сети и отладки",
                    checked = allowLan,
                    onChange = { allowLan = it },
                )
                ToggleRow(
                    title = "Автоподключение",
                    subtitle = "Подключаться при запуске приложения",
                    checked = autoConnect,
                    onChange = { autoConnect = it },
                )
                Button(
                    onClick = {
                        onSave(
                            state.settings.copy(
                                mtu = mtu.toIntOrNull() ?: state.settings.mtu,
                                dns = dns.trim(),
                                ipv6 = ipv6,
                                allowLan = allowLan,
                                autoConnect = autoConnect,
                            ),
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QberPrimary,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Save, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Сохранить", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        SplitTunnelCard(
            mode = state.settings.splitMode,
            selectedCount = state.settings.splitApps.size,
            onModeChange = onSplitModeChange,
            onOpenApps = onOpenSplitApps,
        )

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    "Аккаунт",
                    color = QberText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                InfoRow("Email", state.email.ifBlank { "—" })
                InfoRow("Сервер API", state.settings.serverUrl)
                InfoRow("Версия", state.version)
                InfoRow("Платформа", "Android")
                Spacer(Modifier.height(5.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(QberRed.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .clickable(onClick = onLogout),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Logout, null, tint = QberRed)
                    Spacer(Modifier.width(7.dp))
                    Text("Выйти из аккаунта", color = QberRed, fontSize = 12.sp)
                }
            }
        }

        Button(
            onClick = onCheckUpdates,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = QberSurfaceHigh,
                contentColor = QberText,
            ),
        ) {
            Icon(Icons.Rounded.Refresh, null)
            Spacer(Modifier.width(6.dp))
            Text("Проверить обновления", fontWeight = FontWeight.SemiBold)
        }

        Text(
            text = "QberNet Mobile использует тот же API и модели подписки, что и кабинет " +
                "QberNet. Android-клиент обновляется отдельно от Windows-версии.",
            color = QberDim,
            fontSize = 9.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SplitTunnelCard(
    mode: SplitMode,
    selectedCount: Int,
    onModeChange: (SplitMode) -> Unit,
    onOpenApps: () -> Unit,
) {
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Раздельное туннелирование",
                    color = QberText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (mode != SplitMode.Off) {
                    Text(
                        "$selectedCount",
                        color = QberSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                "Какие приложения используют VPN. Сам QberNet всегда остаётся вне туннеля, " +
                    "чтобы аккаунт и подписка работали стабильно.",
                color = QberDim,
                fontSize = 9.5.sp,
                lineHeight = 14.sp,
            )

            SplitModeSelector(mode = mode, onChange = onModeChange)

            Text(
                text = when (mode) {
                    SplitMode.Off -> "Все приложения идут через VPN."
                    SplitMode.Exclude -> "Выбранные приложения идут напрямую, остальные — через VPN."
                    SplitMode.Include -> "Через VPN идут только выбранные приложения."
                },
                color = QberDim,
                fontSize = 9.5.sp,
                lineHeight = 14.sp,
            )

            if (mode != SplitMode.Off) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(QberSurfaceHigh.copy(alpha = 0.6f))
                        .clickable(onClick = onOpenApps)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Apps, null, tint = QberSecondary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Приложения", color = QberText, fontSize = 12.sp)
                        Text(
                            if (selectedCount == 0) {
                                "Ничего не выбрано"
                            } else {
                                "$selectedCount выбрано"
                            },
                            color = QberDim,
                            fontSize = 9.5.sp,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = QberDim)
                }

                if (mode == SplitMode.Include && selectedCount == 0) {
                    Text(
                        text = "Выберите хотя бы одно приложение: пока список пуст, " +
                            "VPN охватывает только сам QberNet.",
                        color = QberAmber,
                        fontSize = 9.5.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun SplitModeSelector(
    mode: SplitMode,
    onChange: (SplitMode) -> Unit,
) {
    val options = listOf(
        SplitMode.Off to "Выкл",
        SplitMode.Exclude to "Исключить",
        SplitMode.Include to "Только",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (option, label) ->
            val active = option == mode
            Text(
                text = label,
                color = if (active) Color.White else QberDim,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) QberPrimary else Color.Transparent)
                    .clickable { onChange(option) }
                    .padding(vertical = 9.dp),
            )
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
            Text(title, color = QberText, fontSize = 12.sp)
            Text(subtitle, color = QberDim, fontSize = 9.5.sp, lineHeight = 13.sp)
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
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = QberDim, fontSize = 10.sp, modifier = Modifier.weight(0.8f))
        Text(value, color = QberText, fontSize = 10.sp, modifier = Modifier.weight(1.6f))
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
