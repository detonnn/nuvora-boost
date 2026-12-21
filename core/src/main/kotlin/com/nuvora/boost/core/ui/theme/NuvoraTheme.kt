package com.nuvora.boost.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Semantic color tokens for Nuvora Boost Light and Dark themes.
 * Designed for soft contrast, clean readability, and zero heavy GPU overhead.
 */
@Immutable
data class NuvoraPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val divider: Color,
    val trackBackground: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

val NuvoraLightPalette = NuvoraPalette(
    isDark = false,
    background = Color(0xFFF5F6F3),
    surface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFFFFFFF),
    primaryAccent = Color(0xFF8BCF35),
    secondaryAccent = Color(0xFFA7DC55),
    primaryContainer = Color(0xFFEAF5D7),
    onPrimary = Color(0xFF17211B),
    primaryText = Color(0xFF17211B),
    secondaryText = Color(0xFF788078),
    mutedText = Color(0xFF8E968E),
    divider = Color(0xFFE8ECE5),
    trackBackground = Color(0xFFEBEEE8),
    success = Color(0xFF26A269),
    warning = Color(0xFFE5A72E),
    danger = Color(0xFFE35D5D)
)

val NuvoraDarkPalette = NuvoraPalette(
    isDark = true,
    background = Color(0xFF101410),
    surface = Color(0xFF1A211B),
    elevatedSurface = Color(0xFF222B23),
    primaryAccent = Color(0xFFA1D94A),
    secondaryAccent = Color(0xFF83BB36),
    primaryContainer = Color(0xFF26381D),
    onPrimary = Color(0xFF101410),
    primaryText = Color(0xFFF1F5EF),
    secondaryText = Color(0xFFA2ADA0),
    mutedText = Color(0xFF7E8A7D),
    divider = Color(0xFF303A30),
    trackBackground = Color(0xFF131814),
    success = Color(0xFF42C77A),
    warning = Color(0xFFF0B84C),
    danger = Color(0xFFF07878)
)

val LocalNuvoraPalette = staticCompositionLocalOf { NuvoraLightPalette }

object NuvoraTheme {
    val colors: NuvoraPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalNuvoraPalette.current
}

private fun NuvoraPalette.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = primaryAccent,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = primaryAccent,
        secondary = secondaryAccent,
        onSecondary = onPrimary,
        secondaryContainer = elevatedSurface,
        onSecondaryContainer = primaryText,
        tertiary = success,
        background = background,
        onBackground = primaryText,
        surface = surface,
        onSurface = primaryText,
        surfaceVariant = elevatedSurface,
        onSurfaceVariant = secondaryText,
        outline = divider,
        outlineVariant = divider,
        error = danger,
        onError = Color(0xFF101410)
    )
} else {
    lightColorScheme(
        primary = primaryAccent,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = primaryText,
        secondary = secondaryAccent,
        onSecondary = onPrimary,
        secondaryContainer = trackBackground,
        onSecondaryContainer = primaryText,
        tertiary = success,
        background = background,
        onBackground = primaryText,
        surface = surface,
        onSurface = primaryText,
        surfaceVariant = trackBackground,
        onSurfaceVariant = secondaryText,
        outline = divider,
        outlineVariant = divider,
        error = danger,
        onError = Color.White
    )
}

private val NuvoraTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    )
)

@Composable
fun NuvoraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) NuvoraDarkPalette else NuvoraLightPalette
    CompositionLocalProvider(LocalNuvoraPalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toMaterialColorScheme(),
            typography = NuvoraTypography,
            content = content
        )
    }
}
