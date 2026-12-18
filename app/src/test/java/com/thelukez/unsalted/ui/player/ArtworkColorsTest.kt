package com.thelukez.unsalted.ui.player

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArtworkColorsTest {
    @Test fun whiteArtGivesDarkBackgroundWithContrast() =
        assertTrue(ColorUtils.calculateContrast(Color.WHITE, playerBackgroundArgb(Color.WHITE)) >= 7.0)

    @Test fun noArtGivesSurfaceColor() = assertEquals(0xFF1C1C20.toInt(), playerBackgroundArgb(null))

    @Test fun everyHueKeepsContrastWithWhiteText() {
        for (hue in 0 until 360 step 5) {
            val vivid = ColorUtils.HSLToColor(floatArrayOf(hue.toFloat(), 1f, 0.5f))
            val contrast = ColorUtils.calculateContrast(Color.WHITE, playerBackgroundArgb(vivid))
            assertTrue("hue $hue contrast $contrast", contrast >= 7.0)
        }
    }

    @Test fun saturationAndLightnessAreClamped() {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(playerBackgroundArgb(Color.rgb(255, 0, 0)), hsl)
        assertTrue(hsl[1] <= 0.61f)
        assertTrue(hsl[2] <= 0.23f)
    }

    @Test fun backgroundIsOpaque() =
        assertEquals(0xFF, Color.alpha(playerBackgroundArgb(Color.rgb(10, 200, 30))))
}
