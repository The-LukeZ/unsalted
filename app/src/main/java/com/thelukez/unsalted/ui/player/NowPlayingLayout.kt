package com.thelukez.unsalted.ui.player

import androidx.compose.ui.unit.Dp

/** The expanded player uses its landscape row when the available area is wider than tall. */
internal fun isLandscapeLayout(width: Dp, height: Dp): Boolean = width > height

/**
 * Side of the square the landscape artwork column takes: as high as the screen, but at most half its
 * width, so a narrow window (split screen) keeps room for the controls.
 */
internal fun landscapeArtworkSide(width: Dp, height: Dp): Dp = minOf(height, width / 2)
