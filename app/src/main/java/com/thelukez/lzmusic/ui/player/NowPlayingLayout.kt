package com.thelukez.lzmusic.ui.player

import androidx.compose.ui.unit.Dp

/** The expanded player uses its landscape row when the available area is wider than tall. */
internal fun isLandscapeLayout(width: Dp, height: Dp): Boolean = width > height

/**
 * Whether the expanded player's content overflows and scrolls. While it does, the controls region
 * (and the landscape top bar) must not carry the sheet drag, or it would swallow the scroll.
 * [maxScrollPx] is `ScrollState.maxValue`, which is `Int.MAX_VALUE` until the first measure.
 */
internal fun isContentScrollable(maxScrollPx: Int): Boolean = maxScrollPx > 0
