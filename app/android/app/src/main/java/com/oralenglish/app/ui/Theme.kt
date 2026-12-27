package com.oralenglish.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Visual design tokens.
 *
 * Spacing and radii follow the Fibonacci sequence (5, 8, 13, 21, 34, 55), whose successive
 * ratios converge on phi = 1.618. The same scale governs page gutters, card padding, section
 * rhythm, corner radii and type steps, so every screen shares one proportion system.
 * Screen columns split content and action at 0.618 / 0.382 (golden section).
 */
object DesignTokens {
    const val PHI = 1.618f
    const val MAJOR = 0.618f
    const val MINOR = 0.382f

    val Space1 = 5.dp
    val Space2 = 8.dp
    val Space3 = 13.dp
    val Space4 = 21.dp
    val Space5 = 34.dp
    val Space6 = 55.dp

    val RadiusSm = 8.dp
    val RadiusMd = 13.dp
    val RadiusLg = 21.dp
    val RadiusXl = 34.dp

    val CardBorder = 1.dp
    val AccentRail = 4.dp
}

/**
 * Low-arousal palette for sustained language practice.
 *
 * ~60% neutral ground, ~30% deep teal-blue family, <10% warm amber and sage accents.
 * No saturated red/green score coding; all foreground/background pairs meet WCAG AA 4.5:1.
 */
internal object AppColors {
    val Light = lightColorScheme(
        primary = Color(0xFF1B6B76),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD4EAEE),
        onPrimaryContainer = Color(0xFF0E3C45),
        secondary = Color(0xFFA96534),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF6E4D5),
        onSecondaryContainer = Color(0xFF6F3E1C),
        tertiary = Color(0xFF398065),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDFEFE7),
        onTertiaryContainer = Color(0xFF154535),
        background = Color(0xFFF4F7F8),
        onBackground = Color(0xFF172930),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF172930),
        surfaceVariant = Color(0xFFE8EFF1),
        onSurfaceVariant = Color(0xFF4A616A),
        outline = Color(0xFFC3D2D7),
        outlineVariant = Color(0xFFDCE6E9),
        error = Color(0xFFA44A44),
        errorContainer = Color(0xFFF7E3E1),
        onErrorContainer = Color(0xFF682825)
    )

    val Dark = darkColorScheme(
        primary = Color(0xFF7BCBD6),
        onPrimary = Color(0xFF083037),
        primaryContainer = Color(0xFF1A4953),
        onPrimaryContainer = Color(0xFFD8EFF3),
        secondary = Color(0xFFDCA076),
        onSecondary = Color(0xFF3A1E0E),
        secondaryContainer = Color(0xFF4A2E1C),
        onSecondaryContainer = Color(0xFFF8E7D8),
        tertiary = Color(0xFF86C9B1),
        onTertiary = Color(0xFF0D3629),
        tertiaryContainer = Color(0xFF1E4539),
        onTertiaryContainer = Color(0xFFD5EFE5),
        background = Color(0xFF101A1E),
        onBackground = Color(0xFFE7F0F3),
        surface = Color(0xFF18262B),
        onSurface = Color(0xFFE7F0F3),
        surfaceVariant = Color(0xFF22333A),
        onSurfaceVariant = Color(0xFFAFC3CA),
        outline = Color(0xFF3A525C),
        outlineVariant = Color(0xFF2A3E46),
        error = Color(0xFFDE8A84),
        errorContainer = Color(0xFF482322),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    val AppShapes = Shapes(
        extraSmall = RoundedCornerShape(DesignTokens.RadiusSm),
        small = RoundedCornerShape(DesignTokens.RadiusMd),
        medium = RoundedCornerShape(DesignTokens.RadiusLg),
        large = RoundedCornerShape(DesignTokens.RadiusXl),
        extraLarge = RoundedCornerShape(DesignTokens.RadiusXl)
    )
}

/** Type scale grows by ~1.2–1.3 per step; generous line height keeps English sentences readable. */
internal val AppTypography = Typography(
    displayLarge = TextStyle(fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.SemiBold),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun OralEnglishTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) AppColors.Dark else AppColors.Light,
        typography = AppTypography,
        shapes = AppColors.AppShapes,
        content = content
    )
}
