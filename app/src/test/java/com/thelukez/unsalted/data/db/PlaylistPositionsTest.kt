package com.thelukez.unsalted.data.db

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistPositionsTest {
    @Test fun moveKeepsTheSlotSet() {
        val visible = listOf(PositionedEntry(10, 0), PositionedEntry(11, 2), PositionedEntry(12, 5))
        assertEquals(
            listOf(PositionedEntry(12, 0), PositionedEntry(10, 2), PositionedEntry(11, 5)),
            reassignPositions(visible, from = 2, to = 0),
        )
    }

    @Test fun moveDownShiftsItemsUp() {
        val visible = listOf(PositionedEntry(10, 0), PositionedEntry(11, 2), PositionedEntry(12, 5))
        assertEquals(
            listOf(PositionedEntry(11, 0), PositionedEntry(12, 2), PositionedEntry(10, 5)),
            reassignPositions(visible, from = 0, to = 2),
        )
    }

    @Test fun moveToSameIndexChangesNothing() {
        val visible = listOf(PositionedEntry(10, 0), PositionedEntry(11, 2))
        assertEquals(visible, reassignPositions(visible, from = 1, to = 1))
    }
}
