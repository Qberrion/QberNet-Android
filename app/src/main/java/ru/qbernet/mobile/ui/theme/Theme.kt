package ru.qbernet.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val QberBackground = Color(0xFF0B0612)
val QberSurface = Color(0xFF171024)
val QberSurfaceHigh = Color(0xFF211632)
val QberPrimary = Color(0xFF8B5CF6)
val QberSecondary = Color(0xFF38BDF8)
val QberGreen = Color(0xFF4ADE80)
val QberRed = Color(0xFFFB7185)
val QberAmber = Color(0xFFFBBF24)
val QberText = Color(0xFFF4F1FA)
val QberDim = Color(0xFF9A91AD)

private val QberColors = darkColorScheme(
    primary = QberPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3B1D6E),
    onPrimaryContainer = Color(0xFFEDE4FF),
    secondary = QberSecondary,
    onSecondary = Color(0xFF00131F),
    background = QberBackground,
    onBackground = QberText,
    surface = QberSurface,
    onSurface = QberText,
    surfaceVariant = QberSurfaceHigh,
    onSurfaceVariant = QberDim,
    outline = Color(0xFF453858),
    error = QberRed,
    onError = Color(0xFF2A050B),
)

@Composable
fun QberNetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = QberColors,
        content = content,
    )
}
