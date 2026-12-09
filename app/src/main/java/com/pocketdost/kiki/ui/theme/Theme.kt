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
    val BgDeep = Color(0xFF101116)
    val SurfaceElevated = Color(0xFF171921)
    val SurfaceCard = Color(0xFF1F222C)
    val SurfaceBubbleKiki = Color(0xFF212430)
    val BorderHairline = Color(0x12FFFFFF)

    val TextPrimary = Color(0xFFF3F4F8)
    val TextSecondary = Color(0xFF9BA1B4)
    val TextMuted = Color(0xFF6B7287)

    val AccentChitchat = Color(0xFFFF8562)
    val AccentVent = Color(0xFFA799FF)
    val AccentStudy = Color(0xFF34D399)

    val LiveGreen = Color(0xFF22C55E)
    val LiveRed = Color(0xFFEF4444)
    val StreakAmber = Color(0xFFFBBF24)
}

private val PocketDostColorScheme = darkColorScheme(
    primary = DostColors.AccentChitchat,
    onPrimary = Color(0xFF101116),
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
        fontSize = 15.sp,
        lineHeight = 21.sp,
        color = DostColors.TextPrimary,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 0.1.sp,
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
