package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/**
 * Lets a vertical drag anywhere in a scrolling child move the player sheet. The content scrolls
 * first; once it is at its top, the rest of a downward drag pulls the sheet down. An upward drag
 * pushes a pulled sheet back up before the content scrolls. A fling that arrives while the sheet is
 * pulled, or is left over at the content's top, is handed to [onFling] to settle the sheet.
 */
internal fun sheetNestedScrollConnection(
    state: AnchoredDraggableState<PlayerSheetValue>,
    onFling: suspend (velocityY: Float) -> Unit,
): NestedScrollConnection = object : NestedScrollConnection {
    private fun isPulledDown() = state.offset > state.anchors.minPosition()

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f && isPulledDown()) {
            Offset(0f, state.dispatchRawDelta(available.y))
        } else {
            Offset.Zero
        }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y > 0f) {
            Offset(0f, state.dispatchRawDelta(available.y))
        } else {
            Offset.Zero
        }

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (isPulledDown()) {
            onFling(available.y)
            available
        } else {
            Velocity.Zero
        }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        onFling(available.y)
        return available
    }
}

/**
 * Settles the sheet with [flingBehavior] at [velocityY], the way a drag released on the sheet
 * does: the fling behavior picks the anchor and animates to it inside [AnchoredDraggableState.anchoredDrag].
 */
internal suspend fun AnchoredDraggableState<PlayerSheetValue>.settleWith(
    flingBehavior: FlingBehavior,
    velocityY: Float,
) {
    anchoredDrag {
        val scope = object : ScrollScope {
            override fun scrollBy(pixels: Float): Float {
                val newOffset = (offset + pixels).coerceIn(anchors.minPosition(), anchors.maxPosition())
                val consumed = newOffset - offset
                dragTo(newOffset)
                return consumed
            }
        }
        with(flingBehavior) { scope.performFling(velocityY) }
    }
}
