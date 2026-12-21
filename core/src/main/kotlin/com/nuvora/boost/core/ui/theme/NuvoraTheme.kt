package com.nuvora.boost.core.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Official Nuvora Boost brand constants derived from the Nuvora logo.
 */
object NuvoraBrand {
    val ForestGreen = Color(0xFF003320)
    val WarmIvory = Color(0xFFFDF9E6)
    val Sage = Color(0xFFE8EBDD)
    val LimeAccent = Color(0xFFA1D94A)
}

/**
 * Centralized motion & shape tokens calibrated for smooth 60fps performance
 * across entry-level and flagship Android devices.
 */
object NuvoraMotion {
    const val STANDARD_MS = 280
    const val GAUGE_MS = 650
    const val BAR_MS = 500
    const val SPLASH_MS = 420
    const val PRESS_SCALE = 0.985f
    val EasingCurve: Easing = FastOutSlowInEasing

    fun isReduceMotionEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

object NuvoraShapes {
    val CardCorner = 24.dp
    val ButtonCorner = 16.dp
    val PillCorner = 999.dp
}

/**
 * Semantic color tokens for Nuvora Boost Light (Warm Ivory + Forest Green)
 * and Dark (Deep Forest Night + Warm Ivory + Lime Accent) themes.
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
    val danger: Color,
    val limeAccent: Color = NuvoraBrand.LimeAccent
)

val NuvoraLightPalette = NuvoraPalette(
    isDark = false,
    background = NuvoraBrand.WarmIvory,         // #FDF9E6
    surface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFF3F5EC),
    primaryAccent = NuvoraBrand.ForestGreen,    // #003320
    secondaryAccent = NuvoraBrand.LimeAccent,   // #A1D94A (controlled accent)
    primaryContainer = NuvoraBrand.Sage,        // #E8EBDD
    onPrimary = NuvoraBrand.WarmIvory,          // #FDF9E6
    primaryText = NuvoraBrand.ForestGreen,      // #003320
    secondaryText = Color(0xFF4A5D52),
    mutedText = Color(0xFF6E7F74),
    divider = Color(0xFFDCE2D3),
    trackBackground = NuvoraBrand.Sage,
    success = Color(0xFF1F8A5B),
    warning = Color(0xFFD18F1B),
    danger = Color(0xFFC94A4A)
)

val NuvoraDarkPalette = NuvoraPalette(
    isDark = true,
    background = Color(0xFF071A12),             // Deep Forest Night
    surface = Color(0xFF0E291E),                // Rich Forest Card
    elevatedSurface = Color(0xFF143627),
    primaryAccent = NuvoraBrand.LimeAccent,     // #A1D94A pops on deep forest
    secondaryAccent = Color(0xFF84B838),
    primaryContainer = Color(0xFF193D2D),
    onPrimary = NuvoraBrand.ForestGreen,        // #003320
    primaryText = NuvoraBrand.WarmIvory,        // #FDF9E6
    secondaryText = Color(0xFFB6C6B9),
    mutedText = Color(0xFF859989),
    divider = Color(0xFF234736),
    trackBackground = Color(0xFF0A2017),
    success = Color(0xFF42C77A),
    warning = Color(0xFFF0B84C),
    danger = Color(0xFFF07878)
)

val LocalNuvoraPalette = staticCompositionLocalOf { NuvoraLightPalette }
val LocalReduceMotion = staticCompositionLocalOf { false }

object NuvoraTheme {
    val colors: NuvoraPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalNuvoraPalette.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current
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
        onError = NuvoraBrand.ForestGreen
    )
} else {
    lightColorScheme(
        primary = primaryAccent,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = primaryText,
        secondary = secondaryAccent,
        onSecondary = NuvoraBrand.ForestGreen,
        secondaryContainer = elevatedSurface,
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
        fontSize = 27.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp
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
    val context = LocalContext.current
    val reduceMotion = remember(context) { NuvoraMotion.isReduceMotionEnabled(context) }
    val palette = if (darkTheme) NuvoraDarkPalette else NuvoraLightPalette
    CompositionLocalProvider(
        LocalNuvoraPalette provides palette,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = palette.toMaterialColorScheme(),
            typography = NuvoraTypography,
            content = content
        )
    }
}
