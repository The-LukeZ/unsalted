package com.thelukez.lzmusic.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.up
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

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
}
