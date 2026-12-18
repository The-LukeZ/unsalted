package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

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
 *
 * While [isMouseWheel] is true (a mouse wheel or trackpad scroll, which reports as [NestedScrollSource.UserInput]
 * like a finger) the sheet takes no part: the content still scrolls, but the sheet is never pulled, and nothing
 * would settle it afterwards.
 */
internal fun sheetNestedScrollConnection(
    state: AnchoredDraggableState<PlayerSheetValue>,
    isMouseWheel: () -> Boolean = { false },
    onFling: suspend (velocityY: Float) -> Unit,
): NestedScrollConnection = object : NestedScrollConnection {
    private fun isPulledDown() = state.offset > state.anchors.minPosition()

    private fun isWheel(source: NestedScrollSource) = source == NestedScrollSource.UserInput && isMouseWheel()

    /** Moves the sheet by [delta] and returns how much it took; 0 for a NaN [delta] or before the anchors are set. */
    private fun dispatchRawDelta(delta: Float): Float =
        if (delta.isNaN() || state.offset.isNaN()) 0f else state.dispatchRawDelta(delta)

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f && isPulledDown() && !isWheel(source)) {
            Offset(0f, dispatchRawDelta(available.y))
        } else {
            Offset.Zero
        }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y > 0f && !isWheel(source)) {
            Offset(0f, dispatchRawDelta(available.y))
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
    // A drag that still holds the sheet would cancel a default-priority step; this one takes the sheet over.
    anchoredDrag(PlayerSheetValue.Collapsed, MutatePriority.PreventUserInput) { anchor, _ ->
        dragTo(anchor.positionOf(PlayerSheetValue.Collapsed))
    }
}

/**
 * Whether the last scroll that reached the sheet came from a mouse wheel or trackpad. The nested-scroll source
 * does not say: a wheel reports as [NestedScrollSource.UserInput], like a finger. Set by [trackMouseWheel].
 */
internal class MouseWheelTracker {
    var isWheeling = false
        private set

    internal fun onWheel() { isWheeling = true }
    internal fun onPress() { isWheeling = false }
}

/**
 * Feeds [tracker] from the pointer events that reach this node before its children: a scroll event of a mouse
 * sets it; the next press of any pointer clears it. Consumes nothing.
 */
internal fun Modifier.trackMouseWheel(tracker: MouseWheelTracker): Modifier = pointerInput(tracker) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            when {
                event.type == PointerEventType.Press -> tracker.onPress()
                event.type == PointerEventType.Scroll &&
                    event.changes.any { it.type == PointerType.Mouse } -> tracker.onWheel()
            }
        }
    }
}

/**
 * Runs the settles that nested-scroll flings ask for, one at a time, so a grab can stop the running one.
 * (The sheet's own drag needs no such help: foundation's `anchoredDraggable` starts a drag at once while its
 * own settle animates.)
 */
internal class SheetSettler(
    private val scope: CoroutineScope,
    private val state: AnchoredDraggableState<PlayerSheetValue>,
    private val flingBehavior: FlingBehavior,
) {
    private var job: Job? = null

    val isSettling: Boolean get() = job?.isActive == true

    /** Settles the sheet at [velocityY], replacing a settle that still runs. */
    fun settle(velocityY: Float) {
        job?.cancel()
        job = scope.launch { state.settleWith(flingBehavior, velocityY) }
    }

    /** Stops the running settle, leaving the sheet where it is. Returns whether one was running. */
    fun stop(): Boolean {
        val wasSettling = isSettling
        job?.cancel()
        job = null
        return wasSettling
    }

    /**
     * After a grab that stopped a settle and let go without a drag (a tap), settles it again from where it
     * is, so a tap cannot leave it half open. [grabStopsSettle] calls it only for a tap: a drag has its own
     * release, and foundation's own fling is not visible here (it runs without an animation target).
     */
    suspend fun settleIfLeftBetweenAnchors() {
        withFrameNanos { }
        if (isSettling || state.isAnimationRunning) return
        val closest = state.anchors.closestAnchor(state.offset) ?: return
        if (abs(state.offset - state.anchors.positionOf(closest)) >= 0.5f) settle(0f)
    }
}

/**
 * A finger going down on the sheet stops the settle [settler] is running, so the settle and the finger do not
 * both move the sheet until the drag starts. Letting go without a drag settles the sheet again.
 */
internal fun Modifier.grabStopsSettle(settler: SheetSettler): Modifier = pointerInput(settler) {
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val interrupted = settler.stop()
            var dragged = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) {
                    dragged = true
                }
            } while (event.changes.any { it.pressed })
            // A drag releases through its own fling (foundation's or the nested one); settling again would cancel it.
            if (interrupted && !dragged) launch { settler.settleIfLeftBetweenAnchors() }
        }
    }
}
