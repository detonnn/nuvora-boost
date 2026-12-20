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

// Premium Dark Navy + Cyan/Electric Blue palette tailored for low-GPU-overhead rendering
object NuvoraColors {
    val DeepNavyBg = Color(0xFF060B16)
    val SurfaceNavy = Color(0xFF0D1526)
    val SurfaceElevated = Color(0xFF131E35)
    val CardBorder = Color(0xFF1D2E4F)

    val CyanAccent = Color(0xFF00E5FF)
    val BlueAccent = Color(0xFF2979FF)
    val CyanMuted = Color(0xFF0A394D)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val HealthyGreen = Color(0xFF10B981)
    val CautionAmber = Color(0xFFF59E0B)
    val CriticalCoral = Color(0xFFEF4444)
}

private val NuvoraDarkColorScheme = darkColorScheme(
    primary = NuvoraColors.CyanAccent,
    onPrimary = Color(0xFF002029),
    primaryContainer = NuvoraColors.CyanMuted,
    onPrimaryContainer = NuvoraColors.CyanAccent,
    secondary = NuvoraColors.BlueAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF102A56),
    onSecondaryContainer = Color(0xFFBFD7FF),
    tertiary = NuvoraColors.HealthyGreen,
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
