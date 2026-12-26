package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class GlassPalette(
    val isDark: Boolean,
    val glassFill: Color,
    val glassFillElevated: Color,
    val glassBorder: Color,
    val glassBorderSubtle: Color,
    val highlightTop: Color,
    val mutedText: Color,
    val accentCyan: Color,
    val accentEmerald: Color,
    val accentAzure: Color,
    val accentAmber: Color,
    val accentCoral: Color,
    val accentGreen: Color
)

val LocalGlassPalette = staticCompositionLocalOf {
    GlassPalette(
        isDark = true,
        glassFill = DarkGlassFill,
        glassFillElevated = DarkGlassFillElevated,
        glassBorder = DarkGlassBorder,
        glassBorderSubtle = DarkGlassBorderSubtle,
        highlightTop = Color(0x38FFFFFF),
        mutedText = DarkOnSurfaceMuted,
        accentCyan = FeeCyan,
        accentEmerald = FeeEmerald,
        accentAzure = FeeAzure,
        accentAmber = FeeAmber,
        accentCoral = FeeCoral,
        accentGreen = FeeGreen
    )
}

private val FeeCallDarkScheme = darkColorScheme(
    primary = FeeCyan,
    onPrimary = Color(0xFF001F2E),
    primaryContainer = Color(0xFF093954),
    onPrimaryContainer = Color(0xFFD2F3FF),
    secondary = FeeEmerald,
    onSecondary = Color(0xFF002119),
    secondaryContainer = Color(0xFF063D34),
    onSecondaryContainer = Color(0xFFBDFCE9),
    tertiary = FeeAzure,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    error = FeeCoral,
    onError = Color.White,
    outline = Color(0x40A7B8D4),
    outlineVariant = Color(0x20A7B8D4)
)

private val FeeCallLightScheme = lightColorScheme(
    primary = FeeAzure,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E9FF),
    onPrimaryContainer = Color(0xFF092A5E),
    secondary = Color(0xFF00A884),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF7EA),
    onSecondaryContainer = Color(0xFF003B2C),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    error = Color(0xFFE11D48),
    onError = Color.White,
    outline = Color(0x404F6482),
    outlineVariant = Color(0x204F6482)
)

val FeeCallShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun FeeCallTheme(
    themeMode: String = "SYSTEM",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode.uppercase()) {
        "DARK" -> true
        "LIGHT" -> false
        else -> systemDark
    }
    val glassPalette = if (useDark) {
        GlassPalette(
            isDark = true,
            glassFill = DarkGlassFill,
            glassFillElevated = DarkGlassFillElevated,
            glassBorder = DarkGlassBorder,
            glassBorderSubtle = DarkGlassBorderSubtle,
            highlightTop = Color(0x36FFFFFF),
            mutedText = DarkOnSurfaceMuted,
            accentCyan = FeeCyan,
            accentEmerald = FeeEmerald,
            accentAzure = FeeAzure,
            accentAmber = FeeAmber,
            accentCoral = FeeCoral,
            accentGreen = FeeGreen
        )
    } else {
        GlassPalette(
            isDark = false,
            glassFill = LightGlassFill,
            glassFillElevated = LightGlassFillElevated,
            glassBorder = LightGlassBorder,
            glassBorderSubtle = LightGlassBorderSubtle,
            highlightTop = Color(0xE6FFFFFF),
            mutedText = LightOnSurfaceMuted,
            accentCyan = Color(0xFF0284C7),
            accentEmerald = Color(0xFF059669),
            accentAzure = FeeAzure,
            accentAmber = Color(0xFFD97706),
            accentCoral = Color(0xFFE11D48),
            accentGreen = Color(0xFF16A34A)
        )
    }

    CompositionLocalProvider(LocalGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = if (useDark) FeeCallDarkScheme else FeeCallLightScheme,
            typography = FeeCallTypography,
            shapes = FeeCallShapes,
            content = content
        )
    }
}
