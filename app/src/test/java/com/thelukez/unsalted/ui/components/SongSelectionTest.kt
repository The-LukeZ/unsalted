package com.thelukez.unsalted.ui.components

import com.thelukez.unsalted.testing.song
import org.junit.Assert.assertEquals
import org.junit.Test

class SongSelectionTest {
    @Test fun selectedFollowsListOrderNotTapOrder() =
        assertEquals(listOf(1L, 3L), selectedInListOrder(listOf(song(1), song(2), song(3)), setOf(3, 1)).map { it.id })

    @Test fun selectionPrunedWhenSongLeaves() = assertEquals(setOf(1L), pruneSelection(setOf(1, 2), listOf(song(1))))

    @Test fun selectedIgnoresIdsNotInTheList() =
        assertEquals(listOf(2L), selectedInListOrder(listOf(song(1), song(2)), setOf(2, 9)).map { it.id })

    @Test fun startSelectsOneSongAndActivates() {
        val selection = SongSelection()
        assertEquals(false, selection.isActive)
        selection.start(4)
        assertEquals(setOf(4L), selection.ids)
        assertEquals(true, selection.isActive)
    }

    @Test fun toggleAddsAndRemovesAndEndsWithTheLastSong() {
        val selection = SongSelection()
        selection.start(1)
        selection.toggle(2)
        assertEquals(setOf(1L, 2L), selection.ids)
        selection.toggle(1)
        selection.toggle(2)
        assertEquals(emptySet<Long>(), selection.ids)
        assertEquals(false, selection.isActive)
    }

    @Test fun selectAllTakesEverySongAndClearEndsSelection() {
        val selection = SongSelection()
        selection.selectAll(listOf(song(1), song(2), song(3)))
        assertEquals(setOf(1L, 2L, 3L), selection.ids)
        selection.clear()
        assertEquals(false, selection.isActive)
    }

    @Test fun selectAllCapsAtMax() {
        val selection = SongSelection()
        val songs = (1L..3_000L).map { song(it) }
        val capped = selection.selectAll(songs)
        assertEquals(true, capped)
        assertEquals(SongSelection.MaxSelected, selection.ids.size)
        assertEquals(2_000, SongSelection.MaxSelected)
        // The first songs of the list, in list order.
        assertEquals((1L..2_000L).toSet(), selection.ids)
    }

    @Test fun selectAllUnderTheCapIsNotCapped() {
        val selection = SongSelection()
        assertEquals(false, selection.selectAll((1L..2_000L).map { song(it) }))
        assertEquals(2_000, selection.ids.size)
    }

    @Test fun pruneOnlyChangesTheStateWhenSomethingLeft() {
        val selection = SongSelection(setOf(1, 2))
        selection.prune(listOf(song(1), song(2), song(3)))
        assertEquals(setOf(1L, 2L), selection.ids)
        selection.prune(listOf(song(2)))
        assertEquals(setOf(2L), selection.ids)
    }
}
