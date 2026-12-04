package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LaunchPadExtendedColors(
    val isDark: Boolean,
    val headerBg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val subtleFill: Color,
    val itemFill: Color,
    val itemBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentBlue: Color,
    val pillButtonBg: Color,
    val pillButtonFg: Color,
    val amberBg: Color,
    val amberText: Color,
    val canvasBrush: Brush,
)

private val LightExtendedColors = LaunchPadExtendedColors(
    isDark = false,
    headerBg = Color(0xF2FFFFFF),
    cardBg = LpLightSurface,
    cardBorder = LpLightBorder,
    subtleFill = LpLightSurfaceSubtle,
    itemFill = LpLightItemFill,
    itemBorder = Color(0xFFD7E6FA),
    textPrimary = LpLightTextPrimary,
    textSecondary = LpLightTextSecondary,
    textMuted = LpLightTextMuted,
    accentBlue = LpLightPrimaryBright,
    pillButtonBg = LpLightPrimary,
    pillButtonFg = Color.White,
    amberBg = LpAmberBgLight,
    amberText = LpAmberTextLight,
    canvasBrush = Brush.verticalGradient(
        colors = listOf(LpLightBgTop, LpLightBgMid, LpLightBgBottom),
    ),
)

private val DarkExtendedColors = LaunchPadExtendedColors(
    isDark = true,
    headerBg = Color(0xF20D0F14),
    cardBg = LpDarkSurface,
    cardBorder = LpDarkBorder,
    subtleFill = LpDarkSurfaceSubtle,
    itemFill = LpDarkItemFill,
    itemBorder = LpDarkBorderBlue,
    textPrimary = LpDarkTextPrimary,
    textSecondary = LpDarkTextSecondary,
    textMuted = Color(0xFF9CA3AF),
    accentBlue = LpDarkPrimary,
    pillButtonBg = LpDarkPrimary,
    pillButtonFg = LpDarkOnPrimary,
    amberBg = LpAmberBgDark,
    amberText = LpAmberTextDark,
    canvasBrush = Brush.verticalGradient(
        colors = listOf(LpDarkBgTop, LpDarkBgMid, LpDarkBgBottom),
    ),
)

val LocalLaunchPadColors = staticCompositionLocalOf { DarkExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = LpLightPrimary,
    onPrimary = LpLightOnPrimary,
    primaryContainer = LpLightItemFill,
    onPrimaryContainer = LpLightPrimary,
    secondary = LpLightPrimaryBright,
    onSecondary = Color.White,
    background = LpLightBgMid,
    onBackground = LpLightTextPrimary,
    surface = LpLightSurface,
    onSurface = LpLightTextPrimary,
    surfaceVariant = LpLightSurfaceSubtle,
    onSurfaceVariant = LpLightTextSecondary,
    outline = LpLightBorder,
    outlineVariant = LpLightBorderStrong,
    error = LpRedLive,
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = LpDarkPrimary,
    onPrimary = LpDarkOnPrimary,
    primaryContainer = LpDarkItemFill,
    onPrimaryContainer = LpDarkPrimary,
    secondary = LpDarkPrimarySoft,
    onSecondary = LpDarkOnPrimary,
    background = LpDarkBgBottom,
    onBackground = LpDarkTextPrimary,
    surface = LpDarkSurface,
    onSurface = LpDarkTextPrimary,
    surfaceVariant = LpDarkSurfaceSubtle,
    onSurfaceVariant = LpDarkTextSecondary,
    outline = LpDarkBorder,
    outlineVariant = LpDarkBorderBlue,
    error = LpRedCoral,
    onError = LpDarkOnPrimary,
)

val LaunchPadShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CanvasLaunchPadTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalLaunchPadColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LaunchPadTypography,
            shapes = LaunchPadShapes,
            content = content,
        )
    }
}
