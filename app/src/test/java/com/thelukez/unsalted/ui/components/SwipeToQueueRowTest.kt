package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipeToQueueRowTest {
    @get:Rule val compose = createComposeRule()

    private var adds = 0

    private fun setRow() {
        adds = 0
        compose.setContent {
            SwipeToQueueRow(onAddToQueue = { adds++ }) { rowModifier ->
                Box(rowModifier.fillMaxWidth().height(56.dp).testTag("row"))
            }
        }
    }

    @Test fun swipeRightAddsOnce() {
        setRow()
        compose.onNodeWithTag("row").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1, adds)
    }

    @Test fun shortSwipeRightDoesNotAdd() {
        setRow()
        compose.onNodeWithTag("row").performTouchInput {
            down(Offset(10f, centerY))
            moveBy(Offset(width * 0.15f, 0f), delayMillis = 400)
            advanceEventTime(400)
            up()
        }
        compose.waitForIdle()
        assertEquals(0, adds)
    }

    @Test fun swipeLeftDoesNotAdd() {
        setRow()
        compose.onNodeWithTag("row").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(0, adds)
    }

    @Test fun swipeLeftStillReachesThePager() {
        var page = 0
        compose.setContent {
            val state = rememberPagerState { 2 }
            page = state.currentPage
            HorizontalPager(state, Modifier.testTag("pager")) {
                SwipeToQueueRow(onAddToQueue = { adds++ }) { rowModifier ->
                    Box(rowModifier.fillMaxWidth().height(56.dp))
                }
            }
        }
        adds = 0
        compose.onNodeWithTag("pager").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(1, page)
        assertEquals(0, adds)
    }

    private fun showWithDirection(direction: LayoutDirection) {
        adds = 0
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                SwipeToQueueRow(onAddToQueue = { adds++ }) { rowModifier ->
                    Box(rowModifier.fillMaxWidth().height(56.dp).testTag("row"))
                }
            }
        }
    }

    @Test fun rowFollowsTheFingerAndSpringsBack() {
        setRow()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("row").performTouchInput {
            down(Offset(10f, centerY))
            moveBy(Offset(width * 0.2f, 0f), delayMillis = 400)
        }
        compose.mainClock.advanceTimeByFrame()
        val dragged = compose.onNodeWithTag("row").getBoundsInRoot().left
        assertTrue("row moved to $dragged", dragged > 40.dp)
        // Released short of the threshold, slowly: it goes back to rest and adds nothing.
        compose.onNodeWithTag("row").performTouchInput { advanceEventTime(400); up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(0.dp, compose.onNodeWithTag("row").getBoundsInRoot().left)
        assertEquals(0, adds)
    }

    @Test fun rowStopsAtTheEndOfTheRow() {
        setRow()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("row").performTouchInput {
            down(Offset(10f, centerY))
            moveBy(Offset(width * 3f, 0f))
        }
        compose.mainClock.advanceTimeByFrame()
        val root = compose.onRoot().getBoundsInRoot()
        assertTrue(compose.onNodeWithTag("row").getBoundsInRoot().left <= root.right)
        compose.onNodeWithTag("row").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test fun commitShowsTheAddedToQueueToastOnce() {
        setRow()
        compose.onNodeWithTag("row").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals("Added to queue", ShadowToast.getTextOfLatestToast())
        assertEquals(1, ShadowToast.shownToastCount())
    }

    @Test fun shortSwipeShowsNoToast() {
        setRow()
        compose.onNodeWithTag("row").performTouchInput {
            down(Offset(10f, centerY))
            moveBy(Offset(width * 0.15f, 0f), delayMillis = 400)
            advanceEventTime(400)
            up()
        }
        compose.waitForIdle()
        assertEquals(0, ShadowToast.shownToastCount())
    }

    // Right to left, the end of the row is its left side: swiping left adds and the row slides left.
    @Test fun rtlSwipeLeftAdds() {
        showWithDirection(LayoutDirection.Rtl)
        compose.onNodeWithTag("row").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(1, adds)
    }

    @Test fun rtlSwipeRightDoesNotAdd() {
        showWithDirection(LayoutDirection.Rtl)
        compose.onNodeWithTag("row").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(0, adds)
    }

    @Test fun rtlRowSlidesTowardTheLeft() {
        showWithDirection(LayoutDirection.Rtl)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("row").performTouchInput {
            down(Offset(width - 10f, centerY))
            moveBy(Offset(-width * 0.2f, 0f), delayMillis = 400)
        }
        compose.mainClock.advanceTimeByFrame()
        // The unclipped bounds: the list clips the sliding row to its own bounds.
        val left = compose.onNodeWithTag("row").getUnclippedBoundsInRoot().left
        assertTrue("row moved to $left", left < (-40).dp)
        compose.onNodeWithTag("row").performTouchInput { advanceEventTime(400); up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }
}
