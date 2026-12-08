package ru.qbernet.mobile.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberGreen
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 Б"
    val units = listOf("Б", "КБ", "МБ", "ГБ", "ТБ")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    val digits = if (unit == 0 || value >= 10) 0 else 1
    return String.format(Locale.US, "%.${digits}f %s", value, units[unit])
}

fun formatDuration(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    if (seconds < 60) return "$seconds с"
    val minutes = seconds / 60
    if (minutes < 60) return "$minutes мин"
    val hours = minutes / 60
    return "$hours ч ${minutes % 60} мин"
}

fun formatDateTime(epochMillis: Long): String {
    if (epochMillis <= 0) return "—"
    return SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(epochMillis))
}

fun formatClock(epochMillis: Long): String {
    if (epochMillis <= 0) return "—"
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
}

fun formatSpeed(mbps: Float): String = String.format(Locale.US, "%.1f", mbps)

fun pluralRu(count: Int, one: String, few: String, many: String): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
    return "$count $word"
}

fun flagEmoji(name: String): String? {
    val points = name.codePoints().toArray()
    for (index in 0 until points.size - 1) {
        val first = points[index]
        val second = points[index + 1]
        if (first in 0x1F1E6..0x1F1FF && second in 0x1F1E6..0x1F1FF) {
            return String(Character.toChars(first)) + String(Character.toChars(second))
        }
    }
    return null
}

/** Removes a leading country flag emoji so it can be rendered as a separate badge. */
fun serverDisplayName(name: String): String {
    val points = name.codePoints().toArray()
    var offset = 0
    while (offset + 1 < points.size &&
        points[offset] in 0x1F1E6..0x1F1FF &&
        points[offset + 1] in 0x1F1E6..0x1F1FF
    ) {
        offset += 2
    }
    if (offset == 0) return name.trim()
    return String(points, offset, points.size - offset).trimStart()
}

fun initialOf(name: String, fallback: String = "Q"): String =
    name.trim().firstOrNull()?.uppercase() ?: fallback

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Dot(color, 6)
        Text(
            text = text,
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun ProtocolBadge(
    protocol: String,
    network: String? = null,
    modifier: Modifier = Modifier,
) {
    val color = when (protocol.uppercase()) {
        "HYSTERIA2", "TUIC" -> QberSecondary
        "VMESS", "TROJAN" -> QberPrimary
        "WIREGUARD" -> QberGreen
        else -> QberText
    }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = protocol.uppercase(),
                color = color,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (!network.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .background(QberSurfaceHigh, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = network.uppercase(),
                    color = QberDim,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun MetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color = QberSecondary,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
        Text(value, color = QberText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(label, color = QberDim, fontSize = 8.5.sp, lineHeight = 11.sp)
    }
}

@Composable
fun PingBars(
    ping: Int?,
    modifier: Modifier = Modifier,
) {
    val bars = when {
        ping == null -> 0
        ping < 100 -> 4
        ping < 200 -> 3
        ping < 400 -> 2
        else -> 1
    }
    val color = when {
        ping == null -> QberDim
        ping < 120 -> QberGreen
        ping < 300 -> QberSecondary
        else -> QberRed
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(4) { index ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((5 + index * 3).dp)
                    .background(
                        if (index < bars) color else QberSurfaceHigh,
                        RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}

@Composable
fun TrafficRing(
    progress: Float,
    modifier: Modifier = Modifier,
    ringSize: Dp = 104.dp,
    strokeWidth: Dp = 8.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = QberSurfaceHigh,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(QberSecondary, QberPrimary, QberSecondary),
                ),
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        content()
    }
}

@Composable
fun Sparkline(
    points: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val data = if (points.size < 2) listOf(0f, 0f) else points
        val max = data.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val step = if (data.size > 1) size.width / (data.size - 1) else size.width
        fun x(index: Int) = index * step
        fun y(value: Float) = size.height - (value / max) * (size.height * 0.9f)

        val line = Path()
        data.forEachIndexed { index, value ->
            if (index == 0) line.moveTo(x(index), y(value))
            else line.lineTo(x(index), y(value))
        }
        val fill = Path()
        data.forEachIndexed { index, value ->
            if (index == 0) fill.moveTo(x(index), y(value))
            else fill.lineTo(x(index), y(value))
        }
        fill.lineTo(size.width, size.height)
        fill.lineTo(0f, size.height)
        fill.close()

        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                listOf(color.copy(alpha = 0.30f), Color.Transparent),
                endY = size.height,
            ),
        )
        drawPath(
            path = line,
            color = color,
            style = Stroke(
                width = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(QberSurfaceHigh.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Text(
                text = label,
                color = if (active) Color.White else QberDim,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) QberPrimary else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
fun FilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = if (selected) Color.White else QberDim,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) QberPrimary else QberSurfaceHigh.copy(alpha = 0.55f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, contentDescription = null, tint = QberDim, modifier = Modifier.size(30.dp))
        Text(title, color = QberText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            subtitle,
            color = QberDim,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp,
        )
    }
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = QberText,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = QberDim,
            fontSize = 10.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 10.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f),
        )
    }
}

@Composable
fun SectionTitle(
    title: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = QberText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = QberDim, fontSize = 9.5.sp)
            }
        }
        action?.invoke()
    }
}
