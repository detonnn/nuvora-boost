package com.nuvora.boost.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Premium Midnight / Electric Cyan / Deep Teal palette calibrated for low-GPU-overhead rendering
object NuvoraColors {
    val DeepNavyBg = Color(0xFF070B14)
    val SurfaceNavy = Color(0xFF10182A)
    val SurfaceElevated = Color(0xFF151F35)
    val CardBorder = Color(0xFF253550)

    val CyanAccent = Color(0xFF16D9EA)
    val SecondaryTeal = Color(0xFF10BFA5)
    val BlueAccent = Color(0xFF327CF5)
    val CyanMuted = Color(0xFF0B3544)

    val TextPrimary = Color(0xFFF1F5FA)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val HealthyGreen = Color(0xFF20C997)
    val CautionAmber = Color(0xFFF4B942)
    val CriticalCoral = Color(0xFFEF626C)
}

private val NuvoraDarkColorScheme = darkColorScheme(
    primary = NuvoraColors.CyanAccent,
    onPrimary = Color(0xFF002029),
    primaryContainer = NuvoraColors.CyanMuted,
    onPrimaryContainer = NuvoraColors.CyanAccent,
    secondary = NuvoraColors.SecondaryTeal,
    onSecondary = Color(0xFF00231C),
    secondaryContainer = Color(0xFF0D2E35),
    onSecondaryContainer = Color(0xFFB4F3E8),
    tertiary = NuvoraColors.BlueAccent,
    background = NuvoraColors.DeepNavyBg,
    onBackground = NuvoraColors.TextPrimary,
    surface = NuvoraColors.SurfaceNavy,
    onSurface = NuvoraColors.TextPrimary,
    surfaceVariant = NuvoraColors.SurfaceElevated,
    onSurfaceVariant = NuvoraColors.TextSecondary,
    outline = NuvoraColors.CardBorder,
    error = NuvoraColors.CriticalCoral,
    onError = Color.White
)

private val NuvoraTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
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
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun NuvoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NuvoraDarkColorScheme,
        typography = NuvoraTypography,
        content = content
    )
}
