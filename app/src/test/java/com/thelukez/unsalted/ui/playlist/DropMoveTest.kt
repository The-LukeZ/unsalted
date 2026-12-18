package com.thelukez.unsalted.ui.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DropMoveTest {
    @Test fun dropAtANewPlaceMoves() =
        assertEquals(0 to 2, dropMove(base = listOf(1, 2, 3), latest = listOf(1, 2, 3), shown = listOf(2, 3, 1), songId = 1))

    @Test fun dropAtTheStartPlaceDoesNotMove() =
        assertNull(dropMove(base = listOf(1, 2, 3), latest = listOf(1, 2, 3), shown = listOf(1, 2, 3), songId = 2))

    @Test fun listChangedDuringTheDragDoesNotMove() {
        // A sync removed song 2 while song 1 was dragged: the indices no longer mean the same songs.
        assertNull(dropMove(base = listOf(1, 2, 3), latest = listOf(1, 3), shown = listOf(2, 3, 1), songId = 1))
    }

    @Test fun draggedSongGoneDoesNotMove() =
        assertNull(dropMove(base = listOf(1, 2, 3), latest = listOf(1, 2, 3), shown = listOf(2, 3), songId = 1))
}
