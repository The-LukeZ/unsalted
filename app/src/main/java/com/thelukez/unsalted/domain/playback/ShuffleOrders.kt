package com.thelukez.unsalted.domain.playback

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
 * Existing indices at or after [insertIndex] shift up by [insertCount]. The new indices play last.
 */
fun insertIntoShuffleOrder(order: IntArray, insertIndex: Int, insertCount: Int): IntArray =
    insertAtPosition(order, insertIndex, insertCount, order.size)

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

/**
 * Renumbers a shuffle [order] after Media3's `moveMediaItems(fromIndex, toIndex, newIndex)` moved the items
 * `fromIndex until toIndex` so that the first of them is at [newIndex]. Each entry keeps pointing at the same
 * item, so the play order does not change, only the indices in it.
 */
fun remapOrderAfterMove(order: IntArray, fromIndex: Int, toIndex: Int, newIndex: Int): IntArray {
    val count = order.size
    val layout = (0 until count).toMutableList()
    val block = layout.subList(fromIndex, toIndex).toList()
    layout.subList(fromIndex, toIndex).clear()
    layout.addAll(newIndex, block)
    // layout[newPosition] is the old index of the item that now sits at newPosition.
    val newPositionOf = IntArray(count)
    layout.forEachIndexed { newPosition, oldIndex -> newPositionOf[oldIndex] = newPosition }
    return IntArray(count) { newPositionOf[order[it]] }
}

/** Indices in play order from [firstIndex], following [nextIndex] until it returns -1 or an index repeats. */
fun playOrder(firstIndex: Int, nextIndex: (Int) -> Int): List<Int> {
    val seen = LinkedHashSet<Int>()
    var i = firstIndex
    while (i != -1 && seen.add(i)) i = nextIndex(i)
    return seen.toList()
}
