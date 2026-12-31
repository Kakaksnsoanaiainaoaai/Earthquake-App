package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderLift = androidx.compose.ui.graphics.Color(0xFF213040)

private val QuakeDarkColorScheme = darkColorScheme(
    primary = RadarCyan,
    onPrimary = ObsidianBg,
    primaryContainer = RadarCyanContainer,
    onPrimaryContainer = RadarCyan,
    secondary = StatusActiveGreen,
    onSecondary = ObsidianBg,
    secondaryContainer = StatusActiveGreenBg,
    onSecondaryContainer = StatusActiveGreen,
    tertiary = RiskWaspadaColor,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateCard,
    surfaceContainerHigh = SlateCardElevated,
    surfaceContainerHighest = ColorBorderLift,
    outline = HairlineBorder,
    outlineVariant = HairlineBorderSubtle,
    error = RiskTinggiColor,
    onError = TextPrimary,
    errorContainer = RiskTinggiBg,
    onErrorContainer = RiskTinggiColor
)

val QuakeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun QuakeAlertTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = QuakeDarkColorScheme,
        typography = QuakeTypography,
        shapes = QuakeShapes,
        content = content
    )
}
