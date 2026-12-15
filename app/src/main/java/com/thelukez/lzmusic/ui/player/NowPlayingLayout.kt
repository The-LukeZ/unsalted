package com.thelukez.lzmusic.ui.player

import androidx.compose.ui.unit.Dp

/** The expanded player uses its landscape row when the available area is wider than tall. */
internal fun isLandscapeLayout(width: Dp, height: Dp): Boolean = width > height
