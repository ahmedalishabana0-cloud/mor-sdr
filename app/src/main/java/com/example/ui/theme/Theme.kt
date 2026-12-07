package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MoreSdrLightScheme = lightColorScheme(
    primary = CobaltBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = NavyPrimary,
    secondary = CyanAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF075985),
    tertiary = SurveyGreen,
    onTertiary = Color.White,
    tertiaryContainer = SurveyGreenContainer,
    onTertiaryContainer = Color(0xFF14532D),
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightOutline,
    error = SurveyError,
    errorContainer = SurveyErrorContainer
)

private val MoreSdrDarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF071324),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFE0EEFF),
    secondary = DarkSecondary,
    onSecondary = Color(0xFF071324),
    secondaryContainer = Color(0xFF123854),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFDCFCE7),
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF7F1D1D)
)

@Composable
fun MoreSdrTheme(
    darkTheme: Boolean = false,
    isArabic: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) MoreSdrDarkScheme else MoreSdrLightScheme
    MaterialTheme(
        colorScheme = colors,
        typography = buildAppTypography(isArabic),
        content = content
    )
}
