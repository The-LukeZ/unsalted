package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The connection that lets a drag down anywhere on Now Playing move the player sheet. */
class SheetNestedScrollTest {
    private val state = AnchoredDraggableState(PlayerSheetValue.Expanded).also {
        it.updateAnchors(
            DraggableAnchors {
                PlayerSheetValue.Collapsed at 1000f
                PlayerSheetValue.Expanded at 0f
            },
        )
    }
    private val flings = mutableListOf<Float>()
    private var mouseWheel = false
    private val connection: NestedScrollConnection =
        sheetNestedScrollConnection(state, isMouseWheel = { mouseWheel }) { flings += it }

    private fun pullDown(px: Float) {
        connection.onPostScroll(Offset.Zero, Offset(0f, px), NestedScrollSource.UserInput)
    }

    @Test fun downwardLeftoverMovesSheet() {
        val taken = connection.onPostScroll(Offset.Zero, Offset(0f, 120f), NestedScrollSource.UserInput)
        assertEquals(Offset(0f, 120f), taken)
        assertEquals(120f, state.offset, 0f)
    }

    @Test fun upwardDragWhileExpandedIsNotConsumed() {
        val taken = connection.onPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, taken)
        assertEquals(0f, state.offset, 0f)
    }

    @Test fun upwardDragWhilePulledMovesSheetFirst() {
        pullDown(120f)
        val taken = connection.onPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput)
        assertEquals(Offset(0f, -50f), taken)
        assertEquals(70f, state.offset, 0f)
    }

    @Test fun upwardDragStopsAtExpanded() {
        pullDown(120f)
        val taken = connection.onPreScroll(Offset(0f, -500f), NestedScrollSource.UserInput)
        assertEquals(Offset(0f, -120f), taken)
        assertEquals(0f, state.offset, 0f)
    }

    @Test fun flingWhilePulledIsConsumedAndSettles() {
        pullDown(120f)
        val taken = runBlocking { connection.onPreFling(Velocity(0f, 900f)) }
        assertEquals(Velocity(0f, 900f), taken)
        assertEquals(listOf(900f), flings)
    }

    @Test fun emptyPostFlingAfterPreFlingKeepsTheVelocity() {
        pullDown(120f)
        runBlocking {
            connection.onPreFling(Velocity(0f, 900f))
            // Scrollable always calls onPostFling next, with nothing left when onPreFling took it all.
            val taken = connection.onPostFling(Velocity.Zero, Velocity.Zero)
            assertEquals(Velocity.Zero, taken)
        }
        assertEquals(listOf(900f), flings)
    }

    @Test fun flingWhileExpandedPassesThrough() {
        val taken = runBlocking { connection.onPreFling(Velocity(0f, -900f)) }
        assertEquals(Velocity.Zero, taken)
        assertEquals(emptyList<Float>(), flings)
    }

    @Test fun leftoverFlingSettlesTheSheet() {
        val taken = runBlocking { connection.onPostFling(Velocity.Zero, Velocity(0f, 700f)) }
        assertEquals(Velocity(0f, 700f), taken)
        assertEquals(listOf(700f), flings)
    }

    @Test fun sideMovesDoNotMoveSheet() {
        val taken = connection.onPostScroll(Offset.Zero, Offset(0f, 120f), NestedScrollSource.SideEffect)
        assertEquals(Offset.Zero, taken)
        assertEquals(0f, state.offset, 0f)
    }

    // The wheel (or a trackpad) reports as UserInput, like a finger. It scrolls the content but never the sheet.
    @Test fun mouseWheelAtTopDoesNotMoveSheet() {
        mouseWheel = true
        val taken = connection.onPostScroll(Offset.Zero, Offset(0f, 120f), NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, taken)
        assertEquals(0f, state.offset, 0f)
    }

    @Test fun mouseWheelDoesNotPushAPulledSheetBack() {
        pullDown(120f)
        mouseWheel = true
        val taken = connection.onPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, taken)
        assertEquals(120f, state.offset, 0f)
    }
}
