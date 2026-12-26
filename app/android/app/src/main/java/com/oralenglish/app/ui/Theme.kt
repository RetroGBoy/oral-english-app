package com.oralenglish.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Low-saturation teal-blue primary, soft warm accent for current action only.
// No red/green emotional score bars, no leaderboard colors.
private val LightPalette = lightColorScheme(
    primary = Color(0xFF2C6E7F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9EFF3),
    onPrimaryContainer = Color(0xFF16434F),
    secondary = Color(0xFFB57245),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF7E6D8),
    onSecondaryContainer = Color(0xFF5C341B),
    tertiary = Color(0xFF4B8A73),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE0F1EA),
    background = Color(0xFFF5F8F9),
    onBackground = Color(0xFF1A2A30),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A2A30),
    surfaceVariant = Color(0xFFEAF0F2),
    onSurfaceVariant = Color(0xFF4F646C),
    outline = Color(0xFFC8D6DB),
    outlineVariant = Color(0xFFE1EAED),
    error = Color(0xFFA64B4B),
    errorContainer = Color(0xFFF9E5E5),
    onErrorContainer = Color(0xFF6E2626)
)

private val DarkPalette = darkColorScheme(
    primary = Color(0xFF84D2E0),
    onPrimary = Color(0xFF0B333C),
    primaryContainer = Color(0xFF1C4954),
    onPrimaryContainer = Color(0xFFD6EFF4),
    secondary = Color(0xFFE0A47B),
    onSecondary = Color(0xFF3E2110),
    secondaryContainer = Color(0xFF4A2F1D),
    onSecondaryContainer = Color(0xFFF7E6D8),
    tertiary = Color(0xFF8CCBB5),
    onTertiary = Color(0xFF103A2D),
    tertiaryContainer = Color(0xFF20463A),
    background = Color(0xFF10191D),
    onBackground = Color(0xFFE6EFF2),
    surface = Color(0xFF18242A),
    onSurface = Color(0xFFE6EFF2),
    surfaceVariant = Color(0xFF213139),
    onSurfaceVariant = Color(0xFFB0C3CA),
    outline = Color(0xFF3C535D),
    outlineVariant = Color(0xFF2B3F47),
    error = Color(0xFFE28D8D),
    errorContainer = Color(0xFF4A2424),
    onErrorContainer = Color(0xFFFFDADA)
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun OralEnglishTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkPalette else LightPalette,
        typography = AppTypography,
        content = content
    )
}
