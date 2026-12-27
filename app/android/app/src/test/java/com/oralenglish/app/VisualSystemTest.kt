package com.oralenglish.app.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Objective checks for the visual system: contrast, low-arousal palette, golden scale, type steps. */
class VisualSystemTest {

    private fun luminance(c: Color): Double {
        fun ch(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    private fun saturation(c: Color): Double {
        val hi = maxOf(c.red, c.green, c.blue).toDouble()
        val lo = minOf(c.red, c.green, c.blue).toDouble()
        val denom = 1.0 - abs(hi + lo - 1.0)
        return if (hi == lo || denom <= 0.0) 0.0 else (hi - lo) / denom
    }

    private fun assertAA(label: String, fg: Color, bg: Color) {
        val ratio = contrast(fg, bg)
        assertTrue("$label contrast=$ratio is below 4.5:1", ratio >= 4.5)
    }

    @Test
    fun lightPaletteMeetsWcagAA() {
        val c = AppColors.Light
        assertAA("onBackground/background", c.onBackground, c.background)
        assertAA("onSurface/surface", c.onSurface, c.surface)
        assertAA("onSurfaceVariant/background", c.onSurfaceVariant, c.background)
        assertAA("onPrimary/primary", c.onPrimary, c.primary)
        assertAA("onPrimaryContainer/primaryContainer", c.onPrimaryContainer, c.primaryContainer)
        assertAA("onSecondary/secondary", c.onSecondary, c.secondary)
        assertAA("onSecondaryContainer/secondaryContainer", c.onSecondaryContainer, c.secondaryContainer)
        assertAA("onTertiary/tertiary", c.onTertiary, c.tertiary)
        assertAA("onErrorContainer/errorContainer", c.onErrorContainer, c.errorContainer)
    }

    @Test
    fun darkPaletteMeetsWcagAA() {
        val c = AppColors.Dark
        assertAA("onBackground/background", c.onBackground, c.background)
        assertAA("onSurface/surface", c.onSurface, c.surface)
        assertAA("onSurfaceVariant/surface", c.onSurfaceVariant, c.surface)
        assertAA("onPrimary/primary", c.onPrimary, c.primary)
        assertAA("onPrimaryContainer/primaryContainer", c.onPrimaryContainer, c.primaryContainer)
        assertAA("onSecondary/secondary", c.onSecondary, c.secondary)
        assertAA("onTertiary/tertiary", c.onTertiary, c.tertiary)
    }

    @Test
    fun accentColorsStayLowArousal() {
        for (c in listOf(AppColors.Light.primary, AppColors.Light.secondary, AppColors.Light.tertiary)) {
            val s = saturation(c)
            assertTrue("accent saturation $s too high", s <= 0.72)
        }
    }

    @Test
    fun spacingAndRadiiApproachGoldenRatio() {
        val spaces = listOf(
            DesignTokens.Space1, DesignTokens.Space2, DesignTokens.Space3,
            DesignTokens.Space4, DesignTokens.Space5, DesignTokens.Space6
        )
        val radii = listOf(DesignTokens.RadiusSm, DesignTokens.RadiusMd, DesignTokens.RadiusLg, DesignTokens.RadiusXl)
        for (scale in listOf(spaces, radii)) {
            for (i in 1 until scale.size) {
                val ratio = scale[i].value / scale[i - 1].value
                assertTrue("step ratio $ratio outside golden range", ratio in 1.5..1.75)
            }
        }
        assertEquals(1.0f, DesignTokens.MAJOR + DesignTokens.MINOR, 0.0001f)
        assertEquals(DesignTokens.PHI, DesignTokens.MAJOR / DesignTokens.MINOR, 0.01f)
    }

    @Test
    fun typeScaleIsMonotonicAndReadable() {
        val t = AppTypography
        val steps = listOf(
            t.labelSmall, t.bodySmall, t.labelLarge, t.bodyMedium, t.titleSmall,
            t.bodyLarge, t.titleMedium, t.titleLarge, t.headlineSmall, t.headlineLarge, t.displayLarge
        )
        assertTrue("minimum type size too small", steps.first().fontSize.value >= 11f)
        for (i in 1 until steps.size) {
            assertTrue("type scale not monotonic at $i", steps[i].fontSize.value >= steps[i - 1].fontSize.value)
            assertTrue("line height must exceed font size at $i",
                steps[i].lineHeight.value >= steps[i].fontSize.value * 1.15f)
        }
        assertTrue("headline hierarchy must step up",
            t.displayLarge.fontSize.value > t.headlineLarge.fontSize.value &&
                t.headlineLarge.fontSize.value > t.headlineSmall.fontSize.value &&
                t.headlineSmall.fontSize.value > t.titleLarge.fontSize.value &&
                t.titleLarge.fontSize.value > t.titleMedium.fontSize.value)
    }
}
