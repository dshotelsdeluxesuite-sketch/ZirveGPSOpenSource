package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZirveDarkColorScheme = darkColorScheme(
    primary = SolarAmber,
    onPrimary = OnSolarAmber,
    primaryContainer = SolarAmberContainer,
    onPrimaryContainer = SolarAmber,
    secondary = GlacierCyan,
    onSecondary = OnGlacierCyan,
    secondaryContainer = GlacierCyanContainer,
    onSecondaryContainer = GlacierCyan,
    tertiary = SignalEmerald,
    onTertiary = MidnightSlate,
    background = MidnightSlate,
    onBackground = CrispSnow,
    surface = DeepSlate,
    onSurface = CrispSnow,
    surfaceVariant = PanelSlate,
    onSurfaceVariant = MutedSteel,
    surfaceContainerLowest = MidnightSlate,
    surfaceContainerLow = DeepSlate,
    surfaceContainer = PanelSlate,
    surfaceContainerHigh = ElevatedSlate,
    surfaceContainerHighest = ElevatedSlate,
    outline = BorderSlate,
    outlineVariant = BorderSlate,
    error = CrimsonBeacon,
    onError = CrispSnow
)

val ZirveShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ZirveTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ZirveDarkColorScheme,
        typography = ZirveTypography,
        shapes = ZirveShapes,
        content = content
    )
}
