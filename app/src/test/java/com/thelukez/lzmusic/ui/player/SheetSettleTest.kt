package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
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
}
