package com.pocketdost.kiki.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object DostColors {
    val BgDeep = Color(0xFF0A0B10)
    val SurfaceElevated = Color(0xFF141620)
    val SurfaceCard = Color(0xFF1C1F2C)
    val SurfaceBubbleKiki = Color(0xFF1E2130)
    val BorderHairline = Color(0x14FFFFFF)

    val TextPrimary = Color(0xFFF6F7FB)
    val TextSecondary = Color(0xFF9EA4B8)
    val TextMuted = Color(0xFF6E758C)

    val AccentChitchat = Color(0xFFFF7A59)
    val AccentVent = Color(0xFF9B8CFF)
    val AccentStudy = Color(0xFF2DD4BF)

    val LiveGreen = Color(0xFF22C55E)
    val LiveRed = Color(0xFFEF4444)
    val StreakAmber = Color(0xFFFFB020)
}

private val PocketDostColorScheme = darkColorScheme(
    primary = DostColors.AccentChitchat,
    onPrimary = Color(0xFF0A0B10),
    secondary = DostColors.AccentVent,
    tertiary = DostColors.AccentStudy,
    background = DostColors.BgDeep,
    surface = DostColors.SurfaceElevated,
    surfaceVariant = DostColors.SurfaceCard,
    onBackground = DostColors.TextPrimary,
    onSurface = DostColors.TextPrimary,
    onSurfaceVariant = DostColors.TextSecondary,
    outline = DostColors.BorderHairline,
)

private val PocketDostTypography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        letterSpacing = (-0.4).sp,
        color = DostColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = (-0.2).sp,
        color = DostColors.TextPrimary,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = DostColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = DostColors.TextPrimary,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        color = DostColors.TextSecondary,
    ),
)

@Composable
fun PocketDostTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PocketDostColorScheme,
        typography = PocketDostTypography,
        content = content,
    )
}
