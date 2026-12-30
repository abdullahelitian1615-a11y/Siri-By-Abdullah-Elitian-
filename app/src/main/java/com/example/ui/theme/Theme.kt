package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val EminiDarkColorScheme = darkColorScheme(
    primary = LiquidCyan,
    onPrimary = InkOnAccent,
    primaryContainer = Color(0xFF0E344B),
    onPrimaryContainer = LiquidCyan,
    secondary = LiquidViolet,
    onSecondary = InkOnAccent,
    secondaryContainer = Color(0xFF281C49),
    onSecondaryContainer = LiquidViolet,
    tertiary = LiquidMint,
    onTertiary = InkOnAccent,
    tertiaryContainer = Color(0xFF0E3A2F),
    onTertiaryContainer = LiquidMint,
    background = ObsidianDeep,
    onBackground = InkPrimary,
    surface = ObsidianMid,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = InkSecondary,
    outline = GlassBorderTop,
    outlineVariant = GlassBorderBottom,
    error = LiquidCoral,
    onError = InkOnAccent
)

val EminiShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun EminiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = EminiDarkColorScheme,
        typography = EminiTypography,
        shapes = EminiShapes,
        content = content
    )
}
