package com.lufash.ai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LufashLiquidGlassScheme = darkColorScheme(
    primary = LufashColors.AccentViolet,
    onPrimary = LufashColors.GlassWhite,
    primaryContainer = LufashColors.GlassCardActiveTint,
    onPrimaryContainer = LufashColors.InkPrimary,
    secondary = LufashColors.AccentPink,
    onSecondary = LufashColors.GlassWhite,
    secondaryContainer = LufashColors.GlassRose,
    onSecondaryContainer = LufashColors.InkPrimary,
    tertiary = LufashColors.AccentBlueSoft,
    onTertiary = LufashColors.AccentRoyalDeep,
    tertiaryContainer = LufashColors.GlassSky,
    onTertiaryContainer = LufashColors.InkPrimary,
    background = LufashColors.GlassPearl,
    onBackground = LufashColors.InkPrimary,
    surface = LufashColors.GlassCool,
    onSurface = LufashColors.InkPrimary,
    surfaceVariant = LufashColors.GlassLavender,
    onSurfaceVariant = LufashColors.InkSecondary,
    outline = LufashColors.AccentBorderIndigo,
    outlineVariant = LufashColors.SlateBorder,
    error = LufashColors.StatusError,
    onError = LufashColors.AccentRoyalDeep,
    errorContainer = LufashColors.StatusErrorBg,
    onErrorContainer = LufashColors.StatusError,
)

private val LufashShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LufashTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LufashLiquidGlassScheme,
        typography = LufashTypography,
        shapes = LufashShapes,
        content = content,
    )
}
