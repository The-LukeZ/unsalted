package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/**
 * How far the sheet must be pulled, as a share of its travel, before a slow release settles it at
 * the other anchor. Below 0.5 so a one-thumb pull from about 40 % of the screen height still closes it.
 */
internal const val SheetSettleThreshold = 0.35f

/**
 * The fling behavior for every drag that settles the sheet: its own drag and the nested scroll.
 *
 * Foundation ignores the positional threshold at exactly 0 px/s and settles at the closest anchor
 * (the 50 % midpoint). A finger held still before lifting reports exactly 0, so a zero release is
 * given a 1 px/s push toward the other anchor, which brings the [SheetSettleThreshold] into play.
 */
@Composable
internal fun rememberSheetFlingBehavior(state: AnchoredDraggableState<PlayerSheetValue>): TargetedFlingBehavior {
    val delegate = AnchoredDraggableDefaults.flingBehavior(state, positionalThreshold = { it * SheetSettleThreshold })
    return remember(state, delegate) {
        object : TargetedFlingBehavior {
            override suspend fun ScrollScope.performFling(
                initialVelocity: Float,
                onRemainingDistanceUpdated: (Float) -> Unit,
            ): Float {
                // Offsets grow toward Collapsed, so away from a settled Expanded is positive.
                val towardOther = if (state.settledValue == PlayerSheetValue.Expanded) 1f else -1f
                val velocity = if (initialVelocity == 0f) towardOther else initialVelocity
                return with(delegate) { performFling(velocity, onRemainingDistanceUpdated) }
            }
        }
    }
}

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
        // Scrollable calls this after onPreFling even when that took everything; settling again
        // with 0 would cancel the settle that carries the fling's velocity.
        if (available.y == 0f) return Velocity.Zero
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

/**
 * Settles [settledValue] at Collapsed when the sheet was dragged to its Collapsed bound without a
 * release. Then Now Playing leaves composition under the finger, no fling arrives, no anchoredDrag runs,
 * and [settledValue] stays Expanded, so the next still release is nudged toward the wrong anchor.
 */
internal suspend fun AnchoredDraggableState<PlayerSheetValue>.snapToCollapsedIfStale() {
    if (settledValue == PlayerSheetValue.Collapsed) return
    anchoredDrag(PlayerSheetValue.Collapsed) { anchor, _ -> dragTo(anchor.positionOf(PlayerSheetValue.Collapsed)) }
}
