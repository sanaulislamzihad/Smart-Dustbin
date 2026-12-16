package com.smartbin.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SmartBinPalette(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val cardBackground: Color,
    val cardElevated: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val emerald: Color,
    val cyan: Color,
    val amber: Color,
    val coral: Color,
    val binShellStroke: Color,
    val binGlassFill: Color,
    val binInteriorTrack: Color
)

private val DarkPalette = SmartBinPalette(
    isDark = true,
    backgroundTop = Color(0xFF060B13),
    backgroundBottom = Color(0xFF0D1726),
    cardBackground = Color(0xFF101C2D),
    cardElevated = Color(0xFF16253A),
    cardBorder = Color(0xFF21344F),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    emerald = Color(0xFF10E8A0),
    cyan = Color(0xFF22D3EE),
    amber = Color(0xFFFBBF24),
    coral = Color(0xFFFB4E6D),
    binShellStroke = Color(0xFF3A5273),
    binGlassFill = Color(0xFF0B1524),
    binInteriorTrack = Color(0xFF1A2B42)
)

private val LightPalette = SmartBinPalette(
    isDark = false,
    backgroundTop = Color(0xFFF1F6FB),
    backgroundBottom = Color(0xFFE3ECF5),
    cardBackground = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFF7FAFD),
    cardBorder = Color(0xFFD5E1EE),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    emerald = Color(0xFF059669),
    cyan = Color(0xFF0284C7),
    amber = Color(0xFFD97706),
    coral = Color(0xFFE11D48),
    binShellStroke = Color(0xFF8CA3BE),
    binGlassFill = Color(0xFFEFF5FC),
    binInteriorTrack = Color(0xFFD8E4F1)
)

val LocalSmartBinPalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun SmartBinTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.emerald,
            secondary = palette.cyan,
            tertiary = palette.amber,
            error = palette.coral,
            background = palette.backgroundTop,
            surface = palette.cardBackground,
            surfaceVariant = palette.cardElevated,
            onPrimary = Color(0xFF031A12),
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.cardBorder
        )
    } else {
        lightColorScheme(
            primary = palette.emerald,
            secondary = palette.cyan,
            tertiary = palette.amber,
            error = palette.coral,
            background = palette.backgroundTop,
            surface = palette.cardBackground,
            surfaceVariant = palette.cardElevated,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.cardBorder
        )
    }

    CompositionLocalProvider(LocalSmartBinPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

fun SmartBinPalette.levelAccentColor(fillPercent: Float, fullThreshold: Int): Color {
    return when {
        fillPercent >= fullThreshold -> coral
        fillPercent >= 70f -> amber
        else -> emerald
    }
}
