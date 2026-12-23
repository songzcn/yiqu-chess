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

/** 全局配色：宣纸底色 + 墨色文字 + 朱砂红点缀 */
object Palette {
    val Paper = Color(0xFFF6F0E3)
    val PaperDeep = Color(0xFFEDE3CF)
    val Card = Color(0xFFFFFBF2)
    val Ink = Color(0xFF26231F)
    val InkSoft = Color(0xFF6B6257)
    val InkFaint = Color(0xFF9A9083)
    val Vermilion = Color(0xFFB8452F)
    val VermilionDark = Color(0xFF8E3423)
    val Gold = Color(0xFFC79A4B)
    val Jade = Color(0xFF2F6F5E)
    val JadeDeep = Color(0xFF1E4D42)
    val Slate = Color(0xFF3B5566)
    val Olive = Color(0xFF59613F)
    val OliveDeep = Color(0xFF3D4429)
    val Khaki = Color(0xFFB9A77B)
    val RedTeam = Color(0xFFB3392E)
    val BlueTeam = Color(0xFF2F5C8A)
    val GreenTeam = Color(0xFF3F7A4B)
    val PurpleTeam = Color(0xFF6B4A8A)
    val BoardWood = Color(0xFFE9CFA0)
    val BoardWoodDeep = Color(0xFFD8B67F)
    val BoardLine = Color(0xFF7A5A36)
}

private val LightColors = lightColorScheme(
    primary = Palette.Vermilion,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3D9CE),
    onPrimaryContainer = Palette.VermilionDark,
    secondary = Palette.Jade,
    background = Palette.Paper,
    onBackground = Palette.Ink,
    surface = Palette.Card,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.PaperDeep,
    onSurfaceVariant = Palette.InkSoft,
    outline = Color(0xFFB9AE9B),
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 44.sp, letterSpacing = 2.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = 1.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = 1.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 21.sp),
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
