package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SkyDiveDarkScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = VoidBlack,
    primaryContainer = ColorTokens.CyanContainer,
    onPrimaryContainer = CyanPulse,
    secondary = IndigoPulse,
    onSecondary = InkPrimary,
    secondaryContainer = ColorTokens.IndigoContainer,
    onSecondaryContainer = InkPrimary,
    tertiary = EmeraldTeach,
    onTertiary = VoidBlack,
    error = CrimsonAlert,
    onError = InkPrimary,
    background = VoidBlack,
    onBackground = InkPrimary,
    surface = ObsidianSolid,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = InkSecondary,
    outline = ObsidianBorderStrong,
    outlineVariant = ObsidianBorder,
)

private object ColorTokens {
    val CyanContainer = androidx.compose.ui.graphics.Color(0xFF0E2F3D)
    val IndigoContainer = androidx.compose.ui.graphics.Color(0xFF1E2249)
}

private val SkyDiveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun SkyDiveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SkyDiveDarkScheme,
        typography = SkyDiveTypography,
        shapes = SkyDiveShapes,
        content = content,
    )
}
