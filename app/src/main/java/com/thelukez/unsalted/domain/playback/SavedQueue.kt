package com.thelukez.unsalted.domain.playback

data class SavedQueueItem(val songId: Long, val userQueued: Boolean)

/**
 * A playback queue as stored for restore after restart.
 * [shuffleOrder] lists item indices in play order when [PlayMode.shuffle] is on, empty otherwise.
 */
data class SavedQueue(
    val items: List<SavedQueueItem>,
    val shuffleOrder: List<Int>,
    val currentIndex: Int,
    val positionMs: Long,
    val playMode: PlayMode,
)

/**
 * Drops items whose song ID fails [keep] and renumbers [SavedQueue.currentIndex] and
 * [SavedQueue.shuffleOrder]. A surviving current item keeps its position. Otherwise the next
 * surviving item in play order (wrapping to the start) becomes current at position 0.
 * Returns null when no item survives.
 *
 * A shuffle order that is not a permutation of the item indices, or a current index out of
 * range, is treated as corrupt: the order becomes empty and the current index 0.
 */
fun SavedQueue.keepOnly(keep: (songId: Long) -> Boolean): SavedQueue? {
    if (items.isEmpty()) return null
    val indices = items.indices.toList()
    val currentValid = currentIndex in indices
    val orderValid = shuffleOrder.isEmpty() || shuffleOrder.sorted() == indices
    val current = if (currentValid) currentIndex else 0
    val order = if (currentValid && orderValid) shuffleOrder else emptyList()

    val newIndexOf = IntArray(items.size) { -1 }
    val keptItems = ArrayList<SavedQueueItem>()
    for (i in indices) {
        if (keep(items[i].songId)) {
            newIndexOf[i] = keptItems.size
            keptItems.add(items[i])
        }
    }
    if (keptItems.isEmpty()) return null

    val newOrder = order.mapNotNull { newIndexOf[it].takeIf { index -> index >= 0 } }
    if (newIndexOf[current] >= 0) {
        return copy(
            items = keptItems,
            shuffleOrder = newOrder,
            currentIndex = newIndexOf[current],
            positionMs = positionMs,
        )
    }

    val playOrder = if (playMode.shuffle && order.isNotEmpty()) order else indices
    val start = playOrder.indexOf(current)
    val next = (1 until playOrder.size)
        .map { playOrder[(start + it) % playOrder.size] }
        .first { newIndexOf[it] >= 0 }
    return copy(
        items = keptItems,
        shuffleOrder = newOrder,
        currentIndex = newIndexOf[next],
        positionMs = 0,
    )
}

/** Where to resume: 0 when the saved position is at or past a known duration. */
fun startPositionFor(savedMs: Long, durationMs: Long): Long =
    if (durationMs > 0 && savedMs >= durationMs) 0 else savedMs.coerceAtLeast(0)
