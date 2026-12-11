package com.example.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AppLanguage

// Deep Obsidian, Charcoal, Warm Gold & Ivory Luxury Travel Palette
val ObsidianBg = Color(0xFF0E1116)
val CharcoalSurface = Color(0xFF161B22)
val CharcoalElevated = Color(0xFF1F2630)
val WarmGold = Color(0xFFD4AF37)
val ChampagneGold = Color(0xFFF3D98B)
val DeepBronze = Color(0xFF8C6D1F)
val IvoryBg = Color(0xFFFAF8F3)
val PureCardWhite = Color(0xFFFFFFFF)
val SandSurfaceVariant = Color(0xFFEDE8DC)
val InkPrimary = Color(0xFF12161C)
val InkSecondary = Color(0xFF565E6B)
val BoneText = Color(0xFFF5F2EB)
val MutedSlateText = Color(0xFF9EA7B3)
val EmeraldStatus = Color(0xFF2A9D8F)
val AmberWarning = Color(0xFFE9A825)
val CoralError = Color(0xFFD9534F)

private val DarkPalette = darkColorScheme(
    primary = WarmGold,
    onPrimary = ObsidianBg,
    primaryContainer = DeepBronze,
    onPrimaryContainer = ChampagneGold,
    secondary = ChampagneGold,
    onSecondary = ObsidianBg,
    secondaryContainer = CharcoalElevated,
    onSecondaryContainer = BoneText,
    tertiary = EmeraldStatus,
    onTertiary = Color.White,
    background = ObsidianBg,
    onBackground = BoneText,
    surface = CharcoalSurface,
    onSurface = BoneText,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = MutedSlateText,
    outline = Color(0xFF303846),
    error = CoralError,
    onError = Color.White
)

private val LightPalette = lightColorScheme(
    primary = DeepBronze,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF5E7BD),
    onPrimaryContainer = Color(0xFF2B2004),
    secondary = CharcoalSurface,
    onSecondary = Color.White,
    secondaryContainer = SandSurfaceVariant,
    onSecondaryContainer = InkPrimary,
    tertiary = EmeraldStatus,
    onTertiary = Color.White,
    background = IvoryBg,
    onBackground = InkPrimary,
    surface = PureCardWhite,
    onSurface = InkPrimary,
    surfaceVariant = SandSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = Color(0xFFD6CFC0),
    error = CoralError,
    onError = Color.White
)

val PlayfairDisplayFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold)
)

val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val CairoArabicFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold)
)

fun buildAppTypography(language: AppLanguage): Typography {
    val display = if (language == AppLanguage.ARABIC) CairoArabicFamily else PlayfairDisplayFamily
    val body = if (language == AppLanguage.ARABIC) CairoArabicFamily else PlusJakartaSansFamily
    return Typography(
        displaySmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp,
            lineHeight = 30.sp
        ),
        headlineSmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp
        ),
        titleLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp
        ),
        titleMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp
        ),
        titleSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = 19.sp
        ),
        bodySmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp
        ),
        labelLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp
        ),
        labelMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            lineHeight = 15.sp
        ),
        labelSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 10.5.sp,
            lineHeight = 14.sp
        )
    )
}

val WhatAroundMeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WhatAroundMeTheme(
    darkTheme: Boolean,
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkPalette else LightPalette,
        typography = buildAppTypography(language),
        shapes = WhatAroundMeShapes,
        content = content
    )
}
