package com.thelukez.unsalted.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedQueueTest {
    private fun queue(
        ids: List<Int>,
        current: Int = 0,
        positionMs: Long = 0,
        shuffleOrder: List<Int> = emptyList(),
        userQueued: Set<Int> = emptySet(),
    ) = SavedQueue(
        items = ids.map { SavedQueueItem(it.toLong(), it in userQueued) },
        shuffleOrder = shuffleOrder,
        currentIndex = current,
        positionMs = positionMs,
        playMode = PlayMode(shuffle = shuffleOrder.isNotEmpty(), repeat = RepeatMode.All),
    )

    @Test fun missingCurrentMovesToNextInPlayOrderAtZero() {
        val q = queue(ids = listOf(1, 2, 3, 4), current = 1, positionMs = 30_000)
        val kept = q.keepOnly { it != 2L }!!
        assertEquals(listOf(1L, 3L, 4L), kept.items.map { it.songId })
        assertEquals(1, kept.currentIndex) // song 3
        assertEquals(0L, kept.positionMs)
    }

    @Test fun missingCurrentUsesShuffleOrderWhenShuffled() {
        val q = queue(ids = listOf(1, 2, 3, 4), current = 0, shuffleOrder = listOf(0, 3, 1, 2))
        val kept = q.keepOnly { it != 1L }!!
        assertEquals(listOf(2L, 3L, 4L), kept.items.map { it.songId })
        assertEquals(2, kept.currentIndex) // song 4, next after song 1 in the shuffle order
        assertEquals(listOf(2, 0, 1), kept.shuffleOrder)
    }

    @Test fun allPresentIsUnchanged() {
        val q = queue(ids = listOf(1, 2, 3), current = 2, positionMs = 12_345, shuffleOrder = listOf(1, 2, 0))
        assertEquals(q, q.keepOnly { true })
    }

    @Test fun survivingCurrentKeepsItsPosition() {
        val q = queue(ids = listOf(1, 2, 3, 4), current = 2, positionMs = 30_000)
        val kept = q.keepOnly { it != 1L }!!
        assertEquals(listOf(2L, 3L, 4L), kept.items.map { it.songId })
        assertEquals(1, kept.currentIndex) // still song 3
        assertEquals(30_000L, kept.positionMs)
    }

    @Test fun missingLastCurrentWrapsToFirstSurvivor() {
        val q = queue(ids = listOf(1, 2, 3), current = 2, positionMs = 9_000)
        val kept = q.keepOnly { it != 3L }!!
        assertEquals(listOf(1L, 2L), kept.items.map { it.songId })
        assertEquals(0, kept.currentIndex)
        assertEquals(0L, kept.positionMs)
    }

    @Test fun nothingLeftIsNull() {
        val q = queue(ids = listOf(1, 2, 3), current = 1)
        assertNull(q.keepOnly { false })
    }

    @Test fun userQueuedFlagsFollowTheirItems() {
        val q = queue(ids = listOf(1, 2, 3, 4), current = 0, userQueued = setOf(2, 4))
        val kept = q.keepOnly { it != 1L }!!
        assertEquals(
            listOf(SavedQueueItem(2, true), SavedQueueItem(3, false), SavedQueueItem(4, true)),
            kept.items,
        )
    }

    @Test fun brokenShuffleOrderIsDropped() {
        val q = queue(ids = listOf(1, 2, 3), current = 1, shuffleOrder = listOf(0, 0, 1))
        val kept = q.keepOnly { true }!!
        assertEquals(emptyList<Int>(), kept.shuffleOrder)
    }

    @Test fun shuffleOrderWithWrongLengthIsDropped() {
        val q = queue(ids = listOf(1, 2, 3), current = 1, shuffleOrder = listOf(0, 1))
        assertEquals(emptyList<Int>(), q.keepOnly { true }!!.shuffleOrder)
    }

    @Test fun brokenShuffleOrderFallsBackToListOrderForNextCurrent() {
        val q = queue(ids = listOf(1, 2, 3, 4), current = 1, shuffleOrder = listOf(0, 0, 1, 2))
        val kept = q.keepOnly { it != 2L }!!
        assertEquals(1, kept.currentIndex) // song 3, next in list order
        assertEquals(emptyList<Int>(), kept.shuffleOrder)
    }

    @Test fun outOfRangeCurrentBecomesZero() {
        val q = queue(ids = listOf(1, 2, 3), current = 7, shuffleOrder = listOf(2, 1, 0))
        val kept = q.keepOnly { true }!!
        assertEquals(0, kept.currentIndex)
        assertEquals(emptyList<Int>(), kept.shuffleOrder)
    }

    @Test fun negativeCurrentBecomesZero() {
        val q = queue(ids = listOf(1, 2), current = -1)
        assertEquals(0, q.keepOnly { true }!!.currentIndex)
    }

    @Test fun emptyQueueIsNull() {
        assertNull(queue(ids = emptyList()).keepOnly { true })
    }

    @Test fun positionPastDurationStartsAtZero() {
        assertEquals(0L, startPositionFor(200_000, 180_000))
        assertEquals(0L, startPositionFor(180_000, 180_000))
    }

    @Test fun positionInsideDurationIsKept() {
        assertEquals(60_000L, startPositionFor(60_000, 180_000))
    }

    @Test fun unknownDurationKeepsPosition() {
        assertEquals(5_000L, startPositionFor(5_000, 0))
    }

    @Test fun negativePositionBecomesZero() {
        assertEquals(0L, startPositionFor(-5, 0))
    }
}
