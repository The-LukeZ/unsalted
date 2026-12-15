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

/** Where a slow release of the sheet settles, with the real state and fling behavior. */
@RunWith(RobolectricTestRunner::class)
class SheetSettleTest {
    @get:Rule val compose = createComposeRule()

    private val state = AnchoredDraggableState(PlayerSheetValue.Expanded).also {
        it.updateAnchors(
            DraggableAnchors {
                PlayerSheetValue.Collapsed at 1000f
                PlayerSheetValue.Expanded at 0f
            },
        )
    }
    private lateinit var fling: FlingBehavior
    private lateinit var scope: CoroutineScope

    /**
     * Pulls the sheet [travel] of the way down, releases it at a crawl (1 px/s; exactly 0 would pick the
     * closest anchor and skip the threshold) and returns where it settled.
     */
    private fun releasedAt(travel: Float): PlayerSheetValue {
        compose.setContent {
            fling = rememberSheetFlingBehavior(state)
            scope = rememberCoroutineScope()
        }
        compose.runOnIdle {
            state.dispatchRawDelta(1000f * travel)
            scope.launch { state.settleWith(fling, 1f) }
        }
        compose.waitForIdle()
        return state.currentValue
    }

    @Test fun releaseJustPastThirtyFivePercentCollapses() {
        assertEquals(PlayerSheetValue.Collapsed, releasedAt(0.36f))
    }

    @Test fun releaseJustShortOfThirtyFivePercentReturnsToExpanded() {
        assertEquals(PlayerSheetValue.Expanded, releasedAt(0.34f))
    }
}
