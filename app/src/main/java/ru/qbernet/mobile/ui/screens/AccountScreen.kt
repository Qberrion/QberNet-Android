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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.BalanceInfo
import ru.qbernet.mobile.data.PaymentMethodInfo
import ru.qbernet.mobile.data.SubscriptionInfo
import ru.qbernet.mobile.data.TransactionInfo
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.FilterChip
import ru.qbernet.mobile.ui.components.KeyValueRow
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.Segmented
import ru.qbernet.mobile.ui.components.StatusPill
import ru.qbernet.mobile.ui.components.TrafficRing
import ru.qbernet.mobile.ui.components.formatMoney
import ru.qbernet.mobile.ui.components.formatTraffic
import ru.qbernet.mobile.ui.components.initialOf
import ru.qbernet.mobile.ui.theme.QberAmber
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurface
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    state: UiState,
    onRefresh: () -> Unit,
    onTopUp: (Int, String, String?) -> Unit,
    onLoadMoreTransactions: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var topupOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var devicesOpen by remember { mutableStateOf(false) }
    var methodId by rememberSaveable { mutableStateOf("yookassa") }
    var amountRubles by rememberSaveable { mutableStateOf("500") }
    var optionId by rememberSaveable { mutableStateOf("") }

    val subscription = state.subscription
    val balance = state.balance
    val method = state.paymentMethods.firstOrNull { it.id == methodId }
        ?: state.paymentMethods.firstOrNull()
    val unlimited = (subscription?.trafficLimitGb ?: 0.0) <= 0.0
    val trafficPercent = if (unlimited) {
        1f
    } else {
        ((subscription?.trafficUsedGb ?: 0.0) / (subscription?.trafficLimitGb ?: 1.0))
            .coerceIn(0.0, 1.0)
            .toFloat()
    }
    val cabinetUrl = state.settings.serverUrl
        .removeSuffix("/")
        .removeSuffix("/api")
        .ifBlank { "https://cabinet.qbernet.ru" }
    val userName = state.userName.ifBlank { state.email.substringBefore('@').ifBlank { "QberNet" } }
    val status = when {
        subscription == null -> "нет данных"
        subscription.isExpired -> "истекла"
        subscription.isLimited -> "лимит"
        subscription.isTrial -> "trial"
        subscription.isActive -> "активна"
        else -> subscription.status
    }
    val statusColor = when {
        subscription == null -> QberDim
        subscription.isExpired || subscription.isLimited -> QberRed
        subscription.isActive -> QberGreen
        else -> QberAmber
    }

    LaunchedEffect(method?.id) {
        val target = method ?: return@LaunchedEffect
        if (target.options.isNotEmpty() && target.options.none { it.id == optionId }) {
            optionId = target.options.first().id
        }
        if (target.options.isEmpty()) optionId = ""
        val current = amountRubles.toIntOrNull()?.times(100) ?: 0
        if (current < target.minKopeks) {
            amountRubles = ((target.quickAmounts.firstOrNull() ?: 50000) / 100).toString()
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
            eyebrow = "профиль",
            title = "Аккаунт",
            subtitle = "Тариф, баланс, устройства и история платежей.",
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = QberDim)
                }
            },
        )

        ProfileCard(
            userName = userName,
            email = state.email,
            plan = subscription?.plan ?: "QberNet",
            status = status,
            statusColor = statusColor,
            subscription = subscription,
            onRefresh = onRefresh,
            onLogout = onLogout,
        )

        BalanceCard(
            balance = balance,
            methods = state.paymentMethods,
            onTopUp = { topupOpen = true },
        )

        SubscriptionCard(
            subscription = subscription,
            trafficPercent = trafficPercent,
            unlimited = unlimited,
            onRenew = { openUrl(context, cabinetUrl) },
            onDevices = { devicesOpen = true },
            onCabinet = { openUrl(context, cabinetUrl) },
        )

        if (state.referralCode.isNotBlank()) {
            QCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(QberPrimary.copy(alpha = 0.18f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.StarRate, null, tint = QberSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Реферальный код", color = QberDim, fontSize = 9.sp)
                        Text(
                            state.referralCode,
                            color = QberText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(state.referralCode))
                            Toast.makeText(context, "Код скопирован", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = QberDim)
                    }
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            "Платежи и начисления",
                            color = QberText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(onClick = { historyOpen = true }) {
                        Text("Вся история", fontSize = 10.sp)
                    }
                }
                if (state.transactions.isEmpty()) {
                    Text(
                        "Операций пока нет. Пополнения и списания появятся здесь.",
                        color = QberDim,
                        fontSize = 9.5.sp,
                        lineHeight = 14.sp,
                    )
                } else {
                    state.transactions.take(5).forEach { transaction ->
                        TransactionRow(transaction)
                    }
                }
            }
        }

        QCard {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    "Подписка и кабинет",
                    color = QberText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                KeyValueRow("Тариф", subscription?.plan ?: "QberNet")
                KeyValueRow(
                    "Действует до",
                    subscription?.expiresAt?.take(10)?.replace("-", ".") ?: "—",
                )
                KeyValueRow(
                    "Автопродление",
                    if (subscription?.autopayEnabled == true) {
                        "включено за ${subscription.autopayDaysBefore} дн."
                    } else {
                        "выключено"
                    },
                    valueColor = if (subscription?.autopayEnabled == true) QberGreen else QberDim,
                )
                if (subscription?.requiresTariffSelection == true) {
                    Text(
                        "В кабинете не выбран тариф — продление и обновление подписки могут не сработать.",
                        color = QberAmber,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { openUrl(context, cabinetUrl) },
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QberPrimary,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Открыть кабинет", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onLogout,
                        modifier = Modifier.height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QberRed.copy(alpha = 0.12f),
                            contentColor = QberRed,
                        ),
                    ) {
                        Icon(Icons.Rounded.Logout, null, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }

    if (topupOpen) {
        ModalBottomSheet(
            onDismissRequest = { topupOpen = false },
            containerColor = QberSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Text("Пополнение баланса", color = QberText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Выберите сумму и способ оплаты. Платёж откроется в браузере.",
                    color = QberDim,
                    fontSize = 10.sp,
                )
                val presets = method?.quickAmounts?.takeIf { it.isNotEmpty() }
                    ?: listOf(10000, 30000, 50000, 100000)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.take(4).forEach { kopeks ->
                        FilterChip(
                            text = "${kopeks / 100} ₽",
                            selected = amountRubles.toIntOrNull() == kopeks / 100,
                            onClick = { amountRubles = (kopeks / 100).toString() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedTextField(
                    value = amountRubles,
                    onValueChange = { value -> amountRubles = value.filter(Char::isDigit).take(7) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Сумма, ₽", fontSize = 10.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = accountFieldColors(),
                )
                if (method != null) {
                    Text(
                        "Мин. ${method.minKopeks / 100} ₽ · макс. ${method.maxKopeks / 100} ₽",
                        color = QberDim,
                        fontSize = 8.5.sp,
                    )
                }
                Text("Способ оплаты", color = QberDim, fontSize = 9.5.sp)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.paymentMethods.forEach { item ->
                        val active = item.id == method?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (active) {
                                        QberPrimary.copy(alpha = 0.15f)
                                    } else {
                                        QberSurfaceHigh.copy(alpha = 0.45f)
                                    },
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    methodId = item.id
                                    optionId = item.options.firstOrNull()?.id.orEmpty()
                                }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (active) Icons.Rounded.CheckCircle else Icons.Rounded.AccountBalanceWallet,
                                null,
                                tint = if (active) QberGreen else QberDim,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, color = QberText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    item.description.ifBlank { "Онлайн-платёж" },
                                    color = QberDim,
                                    fontSize = 8.5.sp,
                                )
                            }
                        }
                    }
                }
                val options = method?.options.orEmpty()
                if (options.isNotEmpty()) {
                    Segmented(
                        options = options.map { it.id to it.name },
                        selected = optionId,
                        onSelect = { optionId = it },
                    )
                    options.firstOrNull { it.id == optionId }?.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = QberDim, fontSize = 8.5.sp)
                    }
                }
                Button(
                    onClick = {
                        val kopeks = (amountRubles.toIntOrNull() ?: 0) * 100
                        if (method == null || kopeks < method.minKopeks) {
                            Toast.makeText(context, "Проверьте сумму", Toast.LENGTH_SHORT).show()
                        } else {
                            onTopUp(kopeks, method.id, optionId.ifBlank { null })
                            topupOpen = false
                        }
                    },
                    enabled = !state.topupBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QberPrimary,
                        contentColor = Color.White,
                    ),
                ) {
                    if (state.topupBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.topupBusy) "Создаём платёж…" else "Перейти к оплате",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (historyOpen) {
        ModalBottomSheet(
            onDismissRequest = { historyOpen = false },
            containerColor = QberSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text("История платежей", color = QberText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Всего операций: ${state.transactionTotal} · страница ${state.transactionPage}/${state.transactionPages}",
                    color = QberDim,
                    fontSize = 9.sp,
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    items(state.transactions, key = { it.id }) { transaction ->
                        TransactionRow(transaction)
                    }
                }
                if (state.transactionPage < state.transactionPages) {
                    Button(
                        onClick = onLoadMoreTransactions,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QberSurfaceHigh,
                            contentColor = QberText,
                        ),
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Показать ещё", fontSize = 11.sp)
                    }
                }
            }
        }
    }

    if (devicesOpen) {
        AlertDialog(
            onDismissRequest = { devicesOpen = false },
            containerColor = QberSurfaceHigh,
            title = { Text("Устройства", color = QberText) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    KeyValueRow(
                        "Лимит устройств",
                        subscription?.deviceLimit?.takeIf { it > 0 }?.toString() ?: "не ограничен",
                    )
                    KeyValueRow("Это устройство", state.hwid.take(8).ifBlank { "—" } + "…")
                    Text(
                        state.hwid.ifBlank { "HWID недоступен" },
                        color = QberDim,
                        fontSize = 8.5.sp,
                    )
                    Text(
                        "Если слоты закончились, освободите устройства в кабинете QberNet. " +
                            "Лимит обновится после повторного входа.",
                        color = QberDim,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                    TextButton(
                        onClick = {
                            if (state.hwid.isNotBlank()) {
                                clipboard.setText(AnnotatedString(state.hwid))
                                Toast.makeText(context, "HWID скопирован", Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Скопировать HWID", fontSize = 10.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { openUrl(context, cabinetUrl) }) {
                    Text("Управлять в кабинете", fontSize = 11.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { devicesOpen = false }) {
                    Text("Закрыть", fontSize = 11.sp)
                }
            },
        )
    }
}

@Composable
private fun ProfileCard(
    userName: String,
    email: String,
    plan: String,
    status: String,
    statusColor: Color,
    subscription: SubscriptionInfo?,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
) {
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(
                            Brush.linearGradient(listOf(QberPrimary, QberSecondary)),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        initialOf(userName),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "АККАУНТ QBERNET",
                        color = QberSecondary,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                    )
                    Text(userName, color = QberText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(email.ifBlank { "—" }, color = QberDim, fontSize = 9.sp)
                }
                StatusPill(status, statusColor)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniBadge(Icons.Rounded.VerifiedUser, plan, QberPrimary)
                MiniBadge(
                    Icons.Rounded.Devices,
                    subscription?.deviceLimit?.takeIf { it > 0 }?.let { "до $it" } ?: "—",
                    QberSecondary,
                )
                MiniBadge(
                    Icons.Rounded.StarRate,
                    if (subscription?.isTrial == true) "trial" else if (subscription?.autopayEnabled == true) "авто" else "ручной",
                    QberAmber,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Обновить", fontSize = 10.sp)
                }
                TextButton(onClick = onLogout) {
                    Icon(Icons.Rounded.Logout, null, tint = QberRed, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Выйти", color = QberRed, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun MiniBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, color: Color) {
    Row(
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(12.dp))
        Text(text, color = color, fontSize = 8.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BalanceCard(
    balance: BalanceInfo?,
    methods: List<PaymentMethodInfo>,
    onTopUp: () -> Unit,
) {
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "БАЛАНС",
                color = QberSecondary,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    formatMoney(balance?.rubles ?: 0.0),
                    color = QberText,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                )
            }
            Text(
                "Доступно для продления подписки и докупки трафика.",
                color = QberDim,
                fontSize = 9.5.sp,
            )
            Text(
                if (methods.isEmpty()) {
                    "Способы оплаты загрузятся после обновления"
                } else {
                    "Оплата: " + methods.joinToString(", ") { it.name }
                },
                color = QberDim,
                fontSize = 8.5.sp,
                maxLines = 2,
            )
            Button(
                onClick = onTopUp,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = QberPrimary,
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Пополнить баланс", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SubscriptionCard(
    subscription: SubscriptionInfo?,
    trafficPercent: Float,
    unlimited: Boolean,
    onRenew: () -> Unit,
    onDevices: () -> Unit,
    onCabinet: () -> Unit,
) {
    QCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ПОДПИСКА",
                        color = QberSecondary,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                    )
                    Text(
                        subscription?.plan ?: "QberNet",
                        color = QberText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                StatusPill(
                    when {
                        subscription == null -> "—"
                        subscription.isExpired -> "истекла"
                        subscription.isLimited -> "лимит"
                        subscription.isTrial -> "trial"
                        subscription.isActive -> "active"
                        else -> subscription.status
                    },
                    when {
                        subscription == null -> QberDim
                        subscription.isExpired || subscription.isLimited -> QberRed
                        subscription.isActive -> QberGreen
                        else -> QberAmber
                    },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrafficRing(progress = trafficPercent, ringSize = 88.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (unlimited) "∞" else "${(trafficPercent * 100).toInt()}%",
                            color = QberText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            if (unlimited) "безлимит" else "трафика",
                            color = QberDim,
                            fontSize = 7.5.sp,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    KeyValueRow(
                        "Осталось",
                        when {
                            subscription == null -> "—"
                            subscription.daysLeft > 9999 -> "∞"
                            else -> "${subscription.daysLeft} дн."
                        },
                    )
                    KeyValueRow(
                        "Трафик",
                        subscription?.let {
                            formatTraffic(it.trafficUsedGb, it.trafficLimitGb)
                        } ?: "—",
                    )
                    KeyValueRow(
                        "Устройства",
                        subscription?.deviceLimit?.takeIf { it > 0 }?.toString() ?: "—",
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(QberSurfaceHigh, RoundedCornerShape(3.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(trafficPercent)
                        .height(5.dp)
                        .background(
                            Brush.horizontalGradient(listOf(QberSecondary, QberPrimary)),
                            RoundedCornerShape(3.dp),
                        ),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                AccountAction("Продлить", Icons.Rounded.AccountBalanceWallet, Modifier.weight(1f), onRenew)
                AccountAction("Устройства", Icons.Rounded.Devices, Modifier.weight(1f), onDevices)
                AccountAction("Кабинет", Icons.Rounded.OpenInNew, Modifier.weight(1f), onCabinet)
            }
        }
    }
}

@Composable
private fun AccountAction(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = QberSecondary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = QberText, fontSize = 9.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TransactionRow(transaction: TransactionInfo) {
    val positive = transaction.amountRubles >= 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberSurfaceHigh.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(
                    if (transaction.kind == "bonus") {
                        QberAmber.copy(alpha = 0.15f)
                    } else if (positive) {
                        QberGreen.copy(alpha = 0.14f)
                    } else {
                        QberRed.copy(alpha = 0.14f)
                    },
                    RoundedCornerShape(9.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    transaction.kind == "bonus" -> "★"
                    positive -> "↘"
                    else -> "↗"
                },
                color = when {
                    transaction.kind == "bonus" -> QberAmber
                    positive -> QberGreen
                    else -> QberRed
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                transaction.description.ifBlank { transaction.type.ifBlank { "Операция" } },
                color = QberText,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                transaction.createdAt.take(16).replace("T", " ").ifBlank { "—" },
                color = QberDim,
                fontSize = 8.sp,
            )
        }
        Text(
            text = "${if (positive) "+" else ""}${formatMoney(transaction.amountRubles)}",
            color = if (positive) QberGreen else QberRed,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun accountFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = QberSecondary,
    unfocusedBorderColor = QberSurfaceHigh,
    focusedLabelColor = QberSecondary,
    unfocusedLabelColor = QberDim,
    focusedTextColor = QberText,
    unfocusedTextColor = QberText,
    cursorColor = QberSecondary,
)

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
    }
}
