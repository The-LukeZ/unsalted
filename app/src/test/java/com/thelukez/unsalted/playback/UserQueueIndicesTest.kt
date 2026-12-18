package com.thelukez.unsalted.playback

import com.thelukez.unsalted.domain.model.QueueItem
import org.junit.Assert.assertEquals
import org.junit.Test

class UserQueueIndicesTest {
    private fun entry(index: Int, userQueued: Boolean) = QueueEntry(
        index = index,
        item = QueueItem(index.toLong(), "Song $index", "Artist", "Album", 1, "artist", 180_000),
        userQueued = userQueued,
    )

    @Test fun returnsQueuedIndicesHighestFirst() {
        val entries = listOf(entry(0, false), entry(3, true), entry(1, true), entry(2, false), entry(4, true))
        assertEquals(listOf(4, 3, 1), userQueueIndicesToClear(entries, currentIndex = 0))
    }

    @Test fun skipsTheCurrentItemEvenWhenItIsQueued() {
        val entries = listOf(entry(0, false), entry(1, true), entry(2, true), entry(3, true))
        assertEquals(listOf(3, 1), userQueueIndicesToClear(entries, currentIndex = 2))
    }

    @Test fun emptyWhenNothingIsQueued() {
        val entries = listOf(entry(0, false), entry(1, false))
        assertEquals(emptyList<Int>(), userQueueIndicesToClear(entries, currentIndex = 0))
    }

    @Test fun emptyWhenOnlyTheCurrentItemIsQueued() {
        val entries = listOf(entry(0, false), entry(1, true))
        assertEquals(emptyList<Int>(), userQueueIndicesToClear(entries, currentIndex = 1))
    }

    @Test fun emptyQueueGivesNothing() {
        assertEquals(emptyList<Int>(), userQueueIndicesToClear(emptyList(), currentIndex = -1))
    }

    @Test fun descendingRangesGroupsRuns() {
        assertEquals(listOf(7..8, 1..3), descendingRanges(listOf(1, 2, 3, 7, 8)))
        assertEquals(listOf(7..8, 1..3), descendingRanges(listOf(8, 1, 3, 7, 2)))
        assertEquals(listOf(5..5, 2..2), descendingRanges(listOf(2, 5)))
        assertEquals(emptyList<IntRange>(), descendingRanges(emptyList()))
    }
}
