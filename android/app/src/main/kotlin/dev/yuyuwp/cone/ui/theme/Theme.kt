package dev.yuyuwp.cone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ConeDarkColorScheme = darkColorScheme(
    primary = ConeOrange,
    onPrimary = ConeDarkOnOrange,
    primaryContainer = Color(0x33FF8800),
    onPrimaryContainer = ConeOrangeLight,
    secondary = ConeCard,
    onSecondary = ConeSignal,
    background = ConeStage,
    onBackground = ConeSignal,
    surface = ConePanel,
    onSurface = ConeSignal,
    surfaceVariant = ConeCard,
    onSurfaceVariant = ConeAsh,
    outline = ConeBorder,
    outlineVariant = ConeLine,
)

@Composable
fun ConeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ConeDarkColorScheme,
        typography = ConeTypography,
        content = content,
    )
}
