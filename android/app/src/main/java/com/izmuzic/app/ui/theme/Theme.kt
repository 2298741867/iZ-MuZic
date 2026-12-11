package com.izmuzic.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CyberDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = AbyssVoid,
    primaryContainer = ElectricCyan.copy(alpha = 0.14f),
    onPrimaryContainer = ElectricCyan,
    secondary = PulsarViolet,
    onSecondary = TextPrimary,
    secondaryContainer = PulsarViolet.copy(alpha = 0.18f),
    onSecondaryContainer = PulsarVioletGlow,
    tertiary = CyberAmber,
    onTertiary = AbyssVoid,
    tertiaryContainer = CyberAmber.copy(alpha = 0.16f),
    onTertiaryContainer = CyberAmber,
    background = AbyssVoid,
    onBackground = TextPrimary,
    surface = DeepSlate,
    onSurface = TextPrimary,
    surfaceVariant = CyberSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = DeepSlate,
    surfaceContainer = CyberSlate,
    surfaceContainerHigh = CyberSlateElevated,
    outline = CyberBorder,
    outlineVariant = CyberBorder.copy(alpha = 0.6f),
    error = SignalCrimson,
    onError = TextPrimary
)

val CyberShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun CovenantWarpTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CyberDarkColorScheme,
        typography = Typography,
        shapes = CyberShapes,
        content = content
    )
}
