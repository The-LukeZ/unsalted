package com.thelukez.unsalted.ui.player

/**
 * How far the player sheet is open: 0 collapsed, 1 expanded.
 *
 * [collapsedAnchor] must be the collapsed anchor the sheet's [offset] was laid out with (the one set on
 * the sheet state), not a freshly computed one: while the mini-player dock moves, a new anchor is
 * computed before the offset snaps to it, and mixing the two would read as a partly open sheet.
 * Either value is NaN before the first layout; then only [expanded] decides.
 */
fun sheetProgress(offset: Float, collapsedAnchor: Float, expanded: Boolean): Float = when {
    !offset.isNaN() && !collapsedAnchor.isNaN() && collapsedAnchor > 0f ->
        (1f - offset / collapsedAnchor).coerceIn(0f, 1f)
    expanded -> 1f
    else -> 0f
}
