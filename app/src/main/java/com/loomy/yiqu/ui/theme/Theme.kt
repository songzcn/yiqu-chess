package com.loomy.yiqu.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 全局配色：明亮糖果色系（青少年友好）+ 清爽纸白底 + 柔墨文字 */
object Palette {
    val Paper = Color(0xFFFFF7EC)
    val PaperDeep = Color(0xFFFFEDD9)
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF2B2A3A)
    val InkSoft = Color(0xFF6B6880)
    val InkFaint = Color(0xFF9C99B0)
    val Vermilion = Color(0xFFF2583F)
    val VermilionDark = Color(0xFFD93D25)
    val Gold = Color(0xFFFFB422)
    val Jade = Color(0xFF0FAE97)
    val JadeDeep = Color(0xFF0A8474)
    val Slate = Color(0xFF3F7BEA)
    val Olive = Color(0xFF64A62C)
    val OliveDeep = Color(0xFF46801A)
    val Khaki = Color(0xFFC9B182)
    val RedTeam = Color(0xFFE5484D)
    val BlueTeam = Color(0xFF3C7FE0)
    val GreenTeam = Color(0xFF3DB866)
    val PurpleTeam = Color(0xFF8E5AD9)
    val BoardWood = Color(0xFFE9CFA0)
    val BoardWoodDeep = Color(0xFFD8B67F)
    val BoardLine = Color(0xFF7A5A36)
    // 新增：糖果辅助色
    val Pink = Color(0xFFFF6B9D)
    val Sky = Color(0xFF4CC4F5)
    val Grape = Color(0xFF7A5AF8)
    val Tangerine = Color(0xFFFF8A3D)
    val Mint = Color(0xFFBDF3E4)
    val Cream = Color(0xFFFFF1D6)
    val Peach = Color(0xFFFFE3D6)
}

private val LightColors = lightColorScheme(
    primary = Palette.Vermilion,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1D8),
    onPrimaryContainer = Palette.VermilionDark,
    secondary = Palette.Jade,
    background = Palette.Paper,
    onBackground = Palette.Ink,
    surface = Palette.Card,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.PaperDeep,
    onSurfaceVariant = Palette.InkSoft,
    outline = Color(0xFFB9B4CC),
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 44.sp, letterSpacing = 1.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 28.sp, letterSpacing = 0.5.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = 0.5.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.5.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.5.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

@Composable
fun YiquTheme(content: @Composable () -> Unit) {
    @Suppress("UNUSED_VARIABLE")
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content,
    )
}
