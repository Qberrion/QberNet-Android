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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.BalanceInfo
import ru.qbernet.mobile.data.PaymentMethodInfo
import ru.qbernet.mobile.data.SubscriptionInfo
import ru.qbernet.mobile.data.TransactionInfo
import ru.qbernet.mobile.ui.components.QCard
import ru.qbernet.mobile.ui.components.ScreenHeader
import ru.qbernet.mobile.ui.components.StatPill
import ru.qbernet.mobile.ui.components.formatMoney
import ru.qbernet.mobile.ui.components.formatTraffic
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@Composable
fun AccountScreen(
    balance: BalanceInfo?,
    subscription: SubscriptionInfo?,
    transactions: List<TransactionInfo>,
    paymentMethods: List<PaymentMethodInfo>,
    onRefresh: () -> Unit,
    onTopUp: (Int) -> Unit,
) {
    val quickAmounts = paymentMethods
        .firstOrNull { it.id == "yookassa" }
        ?.quickAmounts
        ?.takeIf { it.isNotEmpty() }
        ?: listOf(10000, 30000, 50000, 100000)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 18.dp,
            bottom = 18.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(
                eyebrow = "профиль",
                title = "Аккаунт",
                subtitle = "Баланс, подписка и история платежей.",
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = QberDim)
                    }
                },
            )
        }

        item {
            QCard {
                Column {
                    Text("Баланс", color = QberDim, fontSize = 10.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatMoney(balance?.rubles ?: 0.0),
                        color = QberText,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Пополнение через ЮКасса или Telegram Stars",
                        color = QberDim,
                        fontSize = 9.5.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        quickAmounts.take(4).forEach { kopeks ->
                            Text(
                                text = "+${kopeks / 100} ₽",
                                color = QberSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        QberPrimary.copy(alpha = 0.14f),
                                        RoundedCornerShape(11.dp),
                                    )
                                    .clickable { onTopUp(kopeks) }
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        QberPrimary.copy(alpha = 0.3f),
                                        QberSecondary.copy(alpha = 0.2f),
                                    ),
                                ),
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { onTopUp(50000) }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = QberText)
                        Spacer(Modifier.size(5.dp))
                        Text(
                            "Пополнить на 500 ₽",
                            color = QberText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        item {
            QCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Подписка",
                        color = QberText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatPill(
                            "Статус",
                            when {
                                subscription == null -> "—"
                                subscription.isActive -> "Активна"
                                else -> subscription.status
                            },
                            accent = if (subscription?.isActive == true) QberGreen else QberRed,
                            modifier = Modifier.weight(1f),
                        )
                        StatPill(
                            "Осталось",
                            subscription?.let {
                                if (it.daysLeft > 9999) "∞" else "${it.daysLeft} дн."
                            } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatPill(
                            "Трафик",
                            subscription?.let {
                                formatTraffic(it.trafficUsedGb, it.trafficLimitGb)
                            } ?: "—",
                            accent = QberSecondary,
                            modifier = Modifier.weight(1.4f),
                        )
                        StatPill(
                            "Устройства",
                            subscription?.deviceLimit?.takeIf { it > 0 }?.toString() ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        item {
            Text(
                "История операций",
                color = QberText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (transactions.isEmpty()) {
            item {
                QCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(QberSurfaceHigh, RoundedCornerShape(10.dp))
                                .padding(9.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AccountBalanceWallet,
                                null,
                                tint = QberDim,
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Column {
                            Text("Операций пока нет", color = QberText, fontSize = 12.sp)
                            Text(
                                "Пополнения и списания появятся здесь.",
                                color = QberDim,
                                fontSize = 9.5.sp,
                            )
                        }
                    }
                }
            }
        } else {
            items(transactions, key = { it.id }) { transaction ->
                TransactionRow(transaction)
            }
        }
    }
}

@Composable
private fun TransactionRow(transaction: TransactionInfo) {
    val positive = transaction.amountRubles >= 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = transaction.description.ifBlank {
                    transaction.type.ifBlank { "Операция" }
                },
                color = QberText,
                fontSize = 11.5.sp,
                maxLines = 1,
            )
            Text(
                text = transaction.createdAt
                    .replace("T", " ")
                    .take(16)
                    .ifBlank { transaction.type },
                color = QberDim,
                fontSize = 8.5.sp,
            )
        }
        Text(
            text = "${if (positive) "+" else ""}${formatMoney(transaction.amountRubles)}",
            color = if (positive) QberGreen else QberRed,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
