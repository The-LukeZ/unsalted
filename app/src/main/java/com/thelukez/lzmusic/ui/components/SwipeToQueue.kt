package com.thelukez.lzmusic.ui.components

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Share of the row width a swipe must cover to add the song. */
internal const val SWIPE_THRESHOLD_FRACTION = 0.3f

/** Start-to-end speed (px/s) that counts as a fling. */
private const val FLING_VELOCITY_PX = 1_200f

/** A fling only counts after the row moved this share of its width, so a flick that barely moved does not add. */
private const val FLING_MIN_FRACTION = 0.1f

/**
 * Whether releasing a swipe adds the song. [offsetPx] is how far the row sits toward the end of the row and
 * [velocityPx] the release speed in the same direction (negative: moving back toward the start). Reached at
 * [SWIPE_THRESHOLD_FRACTION] of [widthPx], or by a fling once past [FLING_MIN_FRACTION].
 */
internal fun swipeReachesThreshold(offsetPx: Float, widthPx: Float, velocityPx: Float): Boolean {
    if (widthPx <= 0f || offsetPx <= 0f) return false
    if (offsetPx >= widthPx * SWIPE_THRESHOLD_FRACTION) return true
    return velocityPx >= FLING_VELOCITY_PX && offsetPx >= widthPx * FLING_MIN_FRACTION
}

/**
 * Wraps a song row so a start-to-end swipe adds the song to the queue. The row slides over a "queue add"
 * background and springs back on release; it never leaves the list. Past the threshold [onAddToQueue] runs
 * with one haptic tick (on crossing) and a toast.
 *
 * Only start-to-end drags are claimed: an end-to-start drag is left unconsumed, so the library pager still
 * switches tabs. [content] gets a modifier that must go on the row's clickable node, carrying the
 * "Add to queue" custom accessibility action. While [enabled] is false (selection mode) the swipe and the
 * accessibility action are off.
 */
@Composable
fun SwipeToQueueRow(
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (rowModifier: Modifier) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnAdd by rememberUpdatedState(onAddToQueue)
    val currentHaptic by rememberUpdatedState(haptic)
    val currentRtl by rememberUpdatedState(rtl)

    // Distance toward the end of the row, in px, always >= 0 (the sign of the direction is applied when drawing).
    var offset by remember { mutableFloatStateOf(0f) }
    var pastThreshold by remember { mutableStateOf(false) }
    var springBack by remember { mutableStateOf<Job?>(null) }

    fun commit() {
        currentOnAdd()
        Toast.makeText(context, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
    }

    val addLabel = stringResource(R.string.add_to_queue)
    val rowModifier = if (enabled) {
        Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(addLabel) { commit(); true })
        }
    } else {
        Modifier
    }

    val surface = MaterialTheme.colorScheme.background
    val revealColor by animateColorAsState(
        if (pastThreshold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        label = "swipeToQueueReveal",
    )
    val iconColor by animateColorAsState(
        if (pastThreshold) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
        label = "swipeToQueueIcon",
    )

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val dir = if (currentRtl) -1f else 1f
                    // Take the drag only when it starts toward the end; otherwise leave it for the pager.
                    var slopOvershoot = 0f
                    val slopChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                        if (overSlop * dir > 0f) {
                            slopOvershoot = overSlop
                            change.consume()
                        }
                    } ?: return@awaitEachGesture
                    springBack?.cancel()
                    val maxOffset = size.width.toFloat()
                    val threshold = maxOffset * SWIPE_THRESHOLD_FRACTION
                    val tracker = VelocityTracker()
                    tracker.addPointerInputChange(down)
                    tracker.addPointerInputChange(slopChange)
                    // positionChange() reads zero once consumed, so take every delta before consume().
                    offset = (offset + slopOvershoot * dir).coerceIn(0f, maxOffset)
                    val finished = horizontalDrag(slopChange.id) { change ->
                        val deltaX = change.positionChange().x
                        change.consume()
                        tracker.addPointerInputChange(change)
                        offset = (offset + deltaX * dir).coerceIn(0f, maxOffset)
                        val reached = offset >= threshold
                        if (reached && !pastThreshold) {
                            currentHaptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        }
                        pastThreshold = reached
                    }
                    val velocity = tracker.calculateVelocity().x * dir
                    if (finished && swipeReachesThreshold(offset, maxOffset, velocity)) {
                        // A fling commits below the threshold: still give the one tick per add.
                        if (!pastThreshold) {
                            currentHaptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        }
                        commit()
                    }
                    pastThreshold = false
                    springBack = scope.launch {
                        animate(
                            initialValue = offset,
                            targetValue = 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        ) { value, _ -> offset = value }
                    }
                }
            },
    ) {
        // Revealed behind the sliding row; drawn only while the row is off rest.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind { if (offset > 0f) drawRect(revealColor) }
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_queue_add),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.graphicsLayer { alpha = if (offset > 0f) 1f else 0f },
            )
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((offset * (if (rtl) -1f else 1f)).roundToInt(), 0) }
                .drawBehind { if (offset > 0f) drawRect(surface) },
        ) {
            content(rowModifier)
        }
    }
}
