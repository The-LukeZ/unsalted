package com.thelukez.unsalted.data.db

/** The slot ([position]) a song holds inside a playlist. */
data class PositionedEntry(val songId: Long, val position: Int)

/**
 * Moves the item at index [from] to index [to] of [visible] (in position order), then hands the
 * original positions back out in ascending order. Entries not in [visible] (songs hidden because
 * they left the library) are not passed in and keep their positions.
 */
fun reassignPositions(visible: List<PositionedEntry>, from: Int, to: Int): List<PositionedEntry> {
    val slots = visible.map { it.position }
    val moved = visible.toMutableList()
    moved.add(to, moved.removeAt(from))
    return moved.mapIndexed { index, entry -> PositionedEntry(entry.songId, slots[index]) }
}
