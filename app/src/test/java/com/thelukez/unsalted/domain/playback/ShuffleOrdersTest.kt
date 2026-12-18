package com.thelukez.unsalted.domain.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class ShuffleOrdersTest {
    @Test fun shuffledStartingWithIsPermutation() {
        val order = shuffledStartingWith(10, first = 7, random = Random(1))
        assertEquals(7, order[0]); assertEquals((0 until 10).toSet(), order.toSet()); assertEquals(10, order.size)
    }

    @Test fun insertPlaysLast() =
        assertArrayEquals(intArrayOf(2, 0, 1, 3), insertIntoShuffleOrder(intArrayOf(2, 0, 1), insertIndex = 3, insertCount = 1))

    @Test fun insertShiftsLaterIndices() =
        assertArrayEquals(intArrayOf(4, 0, 5, 1, 2), insertIntoShuffleOrder(intArrayOf(2, 0, 3), insertIndex = 1, insertCount = 2))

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

    @Test fun remapOrderAfterMoveRenumbersForMoveMediaItems() {
        // moveMediaItems(1, 3, 4) on [0 1 2 3 4 5] gives [0 3 4 5 1 2]: 0->0, 3->1, 4->2, 5->3, 1->4, 2->5.
        assertArrayEquals(
            intArrayOf(5, 0, 4, 3, 1, 2),
            remapOrderAfterMove(intArrayOf(2, 0, 1, 5, 3, 4), fromIndex = 1, toIndex = 3, newIndex = 4),
        )
    }

    @Test fun remapOrderAfterMoveKeepsTheSamePlayedItems() {
        // The item that was at each old index is at the remapped index, so the sequence of items does not change.
        val items = listOf("a", "b", "c", "d", "e", "f")
        val order = intArrayOf(4, 1, 5, 0, 3, 2)
        val moved = items.toMutableList().apply {
            val block = subList(2, 4).toList()
            subList(2, 4).clear()
            addAll(0, block)
        }
        val remapped = remapOrderAfterMove(order, fromIndex = 2, toIndex = 4, newIndex = 0)
        assertEquals(order.map { items[it] }, remapped.map { moved[it] })
    }

    @Test fun remapOrderAfterMoveIsPermutation() {
        val random = Random(5)
        for (n in 1..8) {
            val order = (0 until n).shuffled(random).toIntArray()
            for (from in 0 until n) for (to in from + 1..n) for (newIndex in 0..n - (to - from)) {
                val remapped = remapOrderAfterMove(order, from, to, newIndex)
                assertEquals("n=$n $from $to $newIndex", (0 until n).toList(), remapped.sorted())
            }
        }
    }

    @Test fun playOrderStopsAtEndOrLoop() {
        assertEquals(listOf(0, 1, 2), playOrder(0) { if (it < 2) it + 1 else -1 })
        assertEquals(listOf(0, 1, 2), playOrder(0) { (it + 1) % 3 })
    }
}
