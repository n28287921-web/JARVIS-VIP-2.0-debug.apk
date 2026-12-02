package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = DeepSpaceNavy,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = OnDeepCyanContainer,
    secondary = CyanGlow,
    onSecondary = DeepSpaceNavy,
    secondaryContainer = ElevatedHudSurface,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldTelemetry,
    onTertiary = DeepSpaceNavy,
    background = DeepSpaceNavy,
    onBackground = TextPrimary,
    surface = MidnightBlueSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedHudSurface,
    onSurfaceVariant = TextSecondary,
    outline = GlassCardBorder,
    outlineVariant = ColorTokens.OutlineDim,
    error = CrimsonAlert,
    onError = DeepSpaceNavy
)

private object ColorTokens {
    val OutlineDim = androidx.compose.ui.graphics.Color(0xFF13294E)
}

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun JarvisVipTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
