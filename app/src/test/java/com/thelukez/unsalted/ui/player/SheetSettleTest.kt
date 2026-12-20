package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Where a release of the sheet settles, with the real state and fling behavior. */
@RunWith(RobolectricTestRunner::class)
class SheetSettleTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var fling: FlingBehavior
    private lateinit var scope: CoroutineScope

    /**
     * Starts the sheet at [from], drags it [travel] of the way toward the other anchor, releases it at
     * [velocity] (px/s, toward that anchor) and returns where it settled.
     */
    private fun releasedAt(
        travel: Float,
        from: PlayerSheetValue = PlayerSheetValue.Expanded,
        velocity: Float = 0f,
    ): PlayerSheetValue {
        val state = AnchoredDraggableState(from)
        state.updateAnchors(
            DraggableAnchors {
                PlayerSheetValue.Collapsed at 1000f
                PlayerSheetValue.Expanded at 0f
            },
        )
        val direction = if (from == PlayerSheetValue.Expanded) 1f else -1f
        compose.setContent {
            fling = rememberSheetFlingBehavior(state)
            scope = rememberCoroutineScope()
        }
        compose.runOnIdle {
            state.dispatchRawDelta(direction * 1000f * travel)
            scope.launch { state.settleWith(fling, direction * velocity) }
        }
        compose.waitForIdle()
        return state.currentValue
    }

    @Test fun releaseJustPastThirtyFivePercentCollapses() {
        assertEquals(PlayerSheetValue.Collapsed, releasedAt(0.36f, velocity = 1f))
    }

    @Test fun releaseJustShortOfThirtyFivePercentReturnsToExpanded() {
        assertEquals(PlayerSheetValue.Expanded, releasedAt(0.34f, velocity = 1f))
    }

    // A finger held still before lifting reports exactly 0 px/s; the threshold must still apply.
    @Test fun stillReleaseJustPastThirtyFivePercentCollapses() {
        assertEquals(PlayerSheetValue.Collapsed, releasedAt(0.36f))
    }

    @Test fun stillReleaseJustShortOfThirtyFivePercentReturnsToExpanded() {
        assertEquals(PlayerSheetValue.Expanded, releasedAt(0.34f))
    }

    @Test fun stillReleaseJustPastThirtyFivePercentUpExpands() {
        assertEquals(PlayerSheetValue.Expanded, releasedAt(0.36f, from = PlayerSheetValue.Collapsed))
    }

    @Test fun stillReleaseJustShortOfThirtyFivePercentUpReturnsToCollapsed() {
        assertEquals(PlayerSheetValue.Collapsed, releasedAt(0.34f, from = PlayerSheetValue.Collapsed))
    }

    // A fling that ends at the content's top, with the sheet not pulled, leaves the sheet open: a still release,
    // a slow one and an upward one all stay at Expanded.
    @Test fun flingReleasedAtTopKeepsSheetOpen() {
        assertEquals(PlayerSheetValue.Expanded, releasedAt(travel = 0f, velocity = 0f))
    }

    @Test fun slowFlingReleasedAtTopKeepsSheetOpen() {
        assertEquals(PlayerSheetValue.Expanded, releasedAt(travel = 0f, velocity = 50f))
    }

    @Test fun upwardFlingReleasedAtTopKeepsSheetOpen() {
        assertEquals(PlayerSheetValue.Expanded, releasedAt(travel = 0f, velocity = -3_000f))
    }

    // Pulled to the closed end, the release (still or fast) settles at Collapsed.
    @Test fun dragToClosedEndCollapses() {
        assertEquals(PlayerSheetValue.Collapsed, releasedAt(travel = 1f))
    }

    @Test fun fastDragToClosedEndCollapses() {
        assertEquals(PlayerSheetValue.Collapsed, releasedAt(travel = 1f, velocity = 3_000f))
    }

    // A long drag down reaches the Collapsed bound while the finger is still down: Now Playing hides, no
    // fling arrives, and settledValue stays Expanded. Hiding must settle it, so a still pull up from the
    // mini-player to 50 % open does not get nudged shut.
    @Test fun stillReleaseUpAfterDragReachedCollapsedBoundExpands() {
        val state = AnchoredDraggableState(PlayerSheetValue.Expanded)
        state.updateAnchors(
            DraggableAnchors {
                PlayerSheetValue.Collapsed at 1000f
                PlayerSheetValue.Expanded at 0f
            },
        )
        compose.setContent {
            fling = rememberSheetFlingBehavior(state)
            scope = rememberCoroutineScope()
        }
        compose.runOnIdle {
            state.dispatchRawDelta(1200f)
            scope.launch { state.snapToCollapsedIfStale() }
        }
        compose.waitForIdle()
        assertEquals(PlayerSheetValue.Collapsed, state.settledValue)
        compose.runOnIdle {
            state.dispatchRawDelta(-500f)
            scope.launch { state.settleWith(fling, 0f) }
        }
        compose.waitForIdle()
        assertEquals(PlayerSheetValue.Expanded, state.currentValue)
    }

    // A drag still holds the sheet (a finger on it, or a wheel scroll) when Now Playing leaves composition.
    // The closing step has to take the sheet over, not wait behind or be cancelled by that drag.
    @Test fun markClosedRunsAtHighPriorityWhenHidden() {
        val state = AnchoredDraggableState(PlayerSheetValue.Expanded)
        state.updateAnchors(
            DraggableAnchors {
                PlayerSheetValue.Collapsed at 1000f
                PlayerSheetValue.Expanded at 0f
            },
        )
        compose.setContent { scope = rememberCoroutineScope() }
        compose.runOnIdle {
            state.dispatchRawDelta(1200f)
            scope.launch {
                state.anchoredDrag(MutatePriority.UserInput) { awaitCancellation() }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle { scope.launch { state.snapToCollapsedIfStale() } }
        compose.waitForIdle()
        assertEquals(PlayerSheetValue.Collapsed, state.settledValue)
    }

    private lateinit var settler: SheetSettler

    private fun showGrabbableSheet(state: AnchoredDraggableState<PlayerSheetValue>) {
        state.updateAnchors(
            DraggableAnchors {
                PlayerSheetValue.Collapsed at 1000f
                PlayerSheetValue.Expanded at 0f
            },
        )
        // Infinite animations and the settle animation run only while the test clock is under manual control.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val flingBehavior = rememberSheetFlingBehavior(state)
            val coroutineScope = rememberCoroutineScope()
            settler = remember { SheetSettler(coroutineScope, state, flingBehavior) }
            Box(Modifier.fillMaxSize().testTag("sheet").grabStopsSettle(settler))
        }
    }

    // The finger lands while a nested-scroll settle is still running: the settle stops, so it and the finger
    // do not both move the sheet.
    @Test fun grabDuringSettleStopsAnimation() {
        val state = AnchoredDraggableState(PlayerSheetValue.Expanded)
        showGrabbableSheet(state)
        compose.runOnUiThread {
            state.dispatchRawDelta(600f)
            settler.settle(0f)
        }
        compose.mainClock.advanceTimeBy(48)
        val moving = state.offset
        compose.mainClock.advanceTimeBy(48)
        assertTrue("settle did not run: $moving to ${state.offset}", state.offset > moving)

        compose.onNodeWithTag("sheet").performTouchInput { down(center) }
        val grabbedAt = state.offset
        compose.mainClock.advanceTimeBy(500)
        assertEquals(grabbedAt, state.offset, 0f)
    }

    // A tap on a settling sheet must not leave it half open.
    @Test fun releaseWithoutDragSettlesAgain() {
        val state = AnchoredDraggableState(PlayerSheetValue.Expanded)
        showGrabbableSheet(state)
        compose.runOnUiThread {
            state.dispatchRawDelta(600f)
            settler.settle(0f)
        }
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithTag("sheet").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(100)
        assertFalse(state.offset == 1000f)
        compose.onNodeWithTag("sheet").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(1000f, state.offset, 0f)
        assertEquals(PlayerSheetValue.Collapsed, state.settledValue)
    }

    // A drag after the grab has its own release (foundation's fling); settling again would cancel it.
    @Test fun dragAfterGrabIsNotSettledAgain() {
        val state = AnchoredDraggableState(PlayerSheetValue.Expanded)
        showGrabbableSheet(state)
        compose.runOnUiThread {
            state.dispatchRawDelta(600f)
            settler.settle(0f)
        }
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithTag("sheet").performTouchInput {
            down(center)
            moveBy(Offset(0f, 200f))
            up()
        }
        val letGoAt = state.offset
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(letGoAt, state.offset, 0f)
    }

    private val wheel = MouseWheelTracker()

    // The wheel scrolls arrive as UserInput, like a finger; only the pointer event tells them apart.
    @Test fun mouseWheelMarksTheTrackerUntilTheNextPress() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.fillMaxSize().testTag("sheet").trackMouseWheel(wheel)) }
        assertFalse(wheel.isWheeling)
        compose.onNodeWithTag("sheet").performMouseInput { scroll(-10f) }
        assertTrue(wheel.isWheeling)
        compose.onNodeWithTag("sheet").performTouchInput { down(center) }
        assertFalse(wheel.isWheeling)
    }
}
