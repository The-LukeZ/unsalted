package com.thelukez.unsalted.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG contrast of the text and accent pairs the app draws, on both schemes. */
class ThemeContrastTest {
    private fun pairs(scheme: ColorScheme) = listOf(
        "onBackground/background" to (scheme.onBackground to scheme.background),
        "onSurface/surface" to (scheme.onSurface to scheme.surface),
        "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
        "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
        "onTertiary/tertiary" to (scheme.onTertiary to scheme.tertiary),
        "primary/background" to (scheme.primary to scheme.background),
    )

    private fun assertAllReadable(scheme: ColorScheme) {
        for ((name, pair) in pairs(scheme)) {
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name is $ratio, needs 4.5", ratio >= 4.5)
        }
    }

    @Test fun lightSchemeTextContrast() = assertAllReadable(LightColorScheme)

    @Test fun darkSchemeTextContrast() = assertAllReadable(DarkColorScheme)

    @Test fun contrastRatioMatchesTheWcagExtremes() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, contrastRatio(Color.White, Color.White), 0.001)
    }
}
