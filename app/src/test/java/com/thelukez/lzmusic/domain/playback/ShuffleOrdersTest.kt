package com.thelukez.lzmusic.domain.playback

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ShuffleOrdersTest {
    @Test fun shuffledStartingWithIsPermutation() {
        val order = shuffledStartingWith(10, first = 7, random = Random(1))
        assertEquals(7, order[0]); assertEquals((0 until 10).toSet(), order.toSet()); assertEquals(10, order.size)
    }

    @Test fun insertAfterCurrentPlaysNext() =
        assertArrayEquals(intArrayOf(2, 3, 0, 1), insertIntoShuffleOrder(intArrayOf(2, 0, 1), currentIndex = 2, insertIndex = 3, insertCount = 1, afterCurrent = true))

    @Test fun insertShiftsLaterIndices() =
        assertArrayEquals(intArrayOf(4, 0, 5, 1, 2), insertIntoShuffleOrder(intArrayOf(2, 0, 3), currentIndex = 2, insertIndex = 1, insertCount = 2, afterCurrent = false))

    @Test fun shuffledStartingWithKeepsQueuedRightAfterFirst() {
        for (seed in 0 until 10) {
            val order = shuffledStartingWith(10, first = 3, random = Random(seed), queued = listOf(8, 4, 5))
            assertEquals(listOf(3, 8, 4, 5), order.take(4))
            assertEquals((0 until 10).toList(), order.sorted())
        }
    }

    @Test fun insertAfterQueueSkipsQueuedBlock() =
        assertArrayEquals(
            intArrayOf(2, 5, 6, 7, 0, 1, 3, 4),
            insertIntoShuffleOrderAfterQueue(intArrayOf(2, 5, 6, 0, 1, 3, 4), currentIndex = 2, insertIndex = 7, insertCount = 1) { it in setOf(5, 6) },
        )

    @Test fun insertAfterQueueGoesBehindTheLastQueuedItemEvenAfterAContextItem() =
        assertArrayEquals(
            intArrayOf(2, 5, 0, 6, 7, 1, 3, 4),
            insertIntoShuffleOrderAfterQueue(intArrayOf(2, 5, 0, 6, 1, 3, 4), currentIndex = 2, insertIndex = 7, insertCount = 1) { it in setOf(5, 6) },
        )

    @Test fun insertAfterQueueWithEmptyBlockGoesRightAfterCurrent() =
        assertArrayEquals(
            intArrayOf(2, 7, 0, 1, 3),
            insertIntoShuffleOrderAfterQueue(intArrayOf(2, 0, 1, 3), currentIndex = 2, insertIndex = 7, insertCount = 1) { false },
        )

    @Test fun insertAfterQueueShiftsLaterIndices() =
        assertArrayEquals(
            intArrayOf(0, 1, 2, 3, 4, 5),
            insertIntoShuffleOrderAfterQueue(intArrayOf(0, 1, 2, 3, 4), currentIndex = 0, insertIndex = 2, insertCount = 1) { it == 1 },
        )

    @Test fun playOrderStopsAtEndOrLoop() {
        assertEquals(listOf(0, 1, 2), playOrder(0) { if (it < 2) it + 1 else -1 })
        assertEquals(listOf(0, 1, 2), playOrder(0) { (it + 1) % 3 })
    }
}
