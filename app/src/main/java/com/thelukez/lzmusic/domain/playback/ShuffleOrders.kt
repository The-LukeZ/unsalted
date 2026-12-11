package com.thelukez.lzmusic.domain.playback

import kotlin.random.Random

/**
 * Random permutation of `0 until count` with [first] at position 0. The [queued] indices keep their given
 * order right after [first]; only the remaining indices are shuffled.
 */
fun shuffledStartingWith(count: Int, first: Int, random: Random, queued: List<Int> = emptyList()): IntArray {
    require(first in 0 until count) { "first=$first out of range for count=$count" }
    val fixed = listOf(first) + queued
    val rest = (0 until count).filter { it !in fixed }.shuffled(random)
    return (fixed + rest).toIntArray()
}

/**
 * Updates a shuffle [order] after [insertCount] items were inserted at [insertIndex] in the playlist.
 * [currentIndex] is the current item's index before the insert. Existing indices at or after
 * [insertIndex] shift up by [insertCount]. New indices go right after the current item's position
 * when [afterCurrent] (or at the end if it is not in [order]), otherwise at the end.
 */
fun insertIntoShuffleOrder(
    order: IntArray,
    currentIndex: Int,
    insertIndex: Int,
    insertCount: Int,
    afterCurrent: Boolean,
): IntArray {
    val currentPos = order.indexOf(currentIndex)
    val at = if (afterCurrent && currentPos >= 0) currentPos + 1 else order.size
    return insertAtPosition(order, insertIndex, insertCount, at)
}

/**
 * Like [insertIntoShuffleOrder], but the new indices go behind the last [isQueued] item that follows the
 * current item (or right after the current item when there is none). Non-queued items between queued ones
 * stay where they are. [isQueued] takes indices from before the insert.
 */
fun insertIntoShuffleOrderAfterQueue(
    order: IntArray,
    currentIndex: Int,
    insertIndex: Int,
    insertCount: Int,
    isQueued: (Int) -> Boolean,
): IntArray {
    val currentPos = order.indexOf(currentIndex)
    var at = if (currentPos >= 0) currentPos + 1 else order.size
    if (currentPos >= 0) {
        for (position in currentPos + 1 until order.size) if (isQueued(order[position])) at = position + 1
    }
    return insertAtPosition(order, insertIndex, insertCount, at)
}

/** Shifts indices at or after [insertIndex] up by [insertCount], then puts the new indices at position [at]. */
private fun insertAtPosition(order: IntArray, insertIndex: Int, insertCount: Int, at: Int): IntArray {
    val shifted = IntArray(order.size) { if (order[it] >= insertIndex) order[it] + insertCount else order[it] }
    val added = IntArray(insertCount) { insertIndex + it }
    return shifted.copyOfRange(0, at) + added + shifted.copyOfRange(at, shifted.size)
}

/** Indices in play order from [firstIndex], following [nextIndex] until it returns -1 or an index repeats. */
fun playOrder(firstIndex: Int, nextIndex: (Int) -> Int): List<Int> {
    val seen = LinkedHashSet<Int>()
    var i = firstIndex
    while (i != -1 && seen.add(i)) i = nextIndex(i)
    return seen.toList()
}
