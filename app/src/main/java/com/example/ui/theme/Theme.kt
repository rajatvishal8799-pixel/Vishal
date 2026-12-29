package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CockpitColorScheme = darkColorScheme(
    primary = SunsetAmber,
    onPrimary = Color(0xFF141005),
    secondary = DaySkyBlue,
    onSecondary = Color(0xFF041420),
    tertiary = GasEmerald,
    onTertiary = Color(0xFF041F10),
    error = BrakeSignalRed,
    onError = Color.White,
    background = NightDeep,
    onBackground = HudTextPrimary,
    surface = CockpitGlassDark,
    onSurface = HudTextPrimary,
    surfaceVariant = CockpitGlassElevated,
    onSurfaceVariant = HudTextSecondary,
    outline = CockpitBorder,
)

@Composable
fun GujaratBusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CockpitColorScheme,
        typography = Typography,
        content = content,
    )
}
