package com.thelukez.unsalted.ui.player

import androidx.core.graphics.ColorUtils

/** The no-art background, the theme's surfaceContainer. */
const val DEFAULT_PLAYER_BACKGROUND_ARGB: Int = 0xFF1C1C20.toInt()

private const val MAX_LIGHTNESS = 0.22f
private const val MAX_SATURATION = 0.6f

/**
 * Darkens an album swatch into a background that keeps white text readable (contrast of at
 * least 7:1). `null` means no art and gives the plain surface color.
 */
fun playerBackgroundArgb(swatchArgb: Int?): Int {
    if (swatchArgb == null) return DEFAULT_PLAYER_BACKGROUND_ARGB
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(swatchArgb, hsl)
    hsl[1] = hsl[1].coerceAtMost(MAX_SATURATION)
    hsl[2] = hsl[2].coerceAtMost(MAX_LIGHTNESS)
    return ColorUtils.HSLToColor(hsl) or (0xFF shl 24)
}
