package com.thelukez.lzmusic.domain.playback

import kotlin.random.Random

/** Random permutation of `0 until count` with [first] at position 0. */
fun shuffledStartingWith(count: Int, first: Int, random: Random): IntArray {
    require(first in 0 until count) { "first=$first out of range for count=$count" }
    val rest = (0 until count).filter { it != first }.shuffled(random)
    return intArrayOf(first) + rest.toIntArray()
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
    val shifted = IntArray(order.size) { if (order[it] >= insertIndex) order[it] + insertCount else order[it] }
    val added = IntArray(insertCount) { insertIndex + it }
    val currentPos = order.indexOf(currentIndex)
    val at = if (afterCurrent && currentPos >= 0) currentPos + 1 else shifted.size
    return shifted.copyOfRange(0, at) + added + shifted.copyOfRange(at, shifted.size)
}

/** Indices in play order from [firstIndex], following [nextIndex] until it returns -1 or an index repeats. */
fun playOrder(firstIndex: Int, nextIndex: (Int) -> Int): List<Int> {
    val seen = LinkedHashSet<Int>()
    var i = firstIndex
    while (i != -1 && seen.add(i)) i = nextIndex(i)
    return seen.toList()
}
