package ru.qbernet.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurface
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText
import ru.qbernet.mobile.vpn.VpnStatus
import java.util.Locale

@Composable
fun QCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = QberSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(modifier = Modifier.padding(18.dp)) { content() }
    }
}

@Composable
fun ScreenHeader(
    eyebrow: String,
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = eyebrow.uppercase(Locale.getDefault()),
            color = QberSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp,
        )
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                color = QberText,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(text = subtitle, color = QberDim, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
fun LogoBadge(size: Int = 56, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size.dp)
            .background(
                Brush.linearGradient(listOf(QberPrimary, QberSecondary)),
                RoundedCornerShape((size / 3).dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Q",
            color = Color.White,
            fontSize = (size / 2.2).sp,
            fontWeight = FontWeight.Black,
        )
    }
}

@Composable
fun StatPill(
    label: String,
    value: String,
    accent: Color = QberText,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(QberSurfaceHigh, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text = label, color = QberDim, fontSize = 9.sp)
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = accent,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun Dot(color: Color, size: Int = 8) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .background(color, CircleShape),
    )
}

fun vpnStatusLabel(status: VpnStatus): String = when (status) {
    VpnStatus.Stopped -> "Выключен"
    VpnStatus.Starting -> "Подключение…"
    VpnStatus.Connected -> "Подключён"
    VpnStatus.Error -> "Ошибка"
}

fun vpnStatusColor(status: VpnStatus): Color = when (status) {
    VpnStatus.Stopped -> QberDim
    VpnStatus.Starting -> QberSecondary
    VpnStatus.Connected -> QberGreen
    VpnStatus.Error -> QberRed
}

fun formatTraffic(usedGb: Double, limitGb: Double): String {
    if (limitGb <= 0.0) return "${formatGb(usedGb)} / ∞"
    return "${formatGb(usedGb)} / ${formatGb(limitGb)}"
}

fun formatGb(value: Double): String =
    if (value >= 100) String.format(Locale.US, "%.0f ГБ", value)
    else String.format(Locale.US, "%.1f ГБ", value)

fun formatMoney(rubles: Double): String =
    if (rubles % 1.0 == 0.0) String.format(Locale.US, "%.0f ₽", rubles)
    else String.format(Locale.US, "%.2f ₽", rubles)

fun formatPing(ping: Int?): String = ping?.let { "$it мс" } ?: "—"
