package com.thelukez.unsalted.playback

import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.thelukez.unsalted.domain.model.Song

// The play order is the current item, then the user queue (songs added with "Add to queue" that have not
// played yet), then the context (the rest of the list the current song was started from). Queue items carry
// KEY_USER_QUEUE in their metadata extras so the controller and the service-side player both see them.
// The pending queue is every flagged item after the current one in play order, wherever the user dragged
// them. Flagged items at or before the current one have played; the "Queued" marker and clearing go by the flag.

/** Metadata extras key that flags a media item as added with "Add to queue". */
const val KEY_USER_QUEUE = "com.thelukez.unsalted.USER_QUEUE"

val MediaItem.isUserQueueItem: Boolean
    get() = mediaMetadata.extras?.getBoolean(KEY_USER_QUEUE) == true

fun MediaItem.asUserQueueItem(): MediaItem {
    val extras = Bundle(mediaMetadata.extras ?: Bundle.EMPTY).apply { putBoolean(KEY_USER_QUEUE, true) }
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

/** Player indices of the pending user queue (flagged items after the current one), in play order. */
internal fun Player.userQueueIndices(): List<Int> {
    val timeline = currentTimeline
    if (timeline.isEmpty) return emptyList()
    val shuffle = shuffleModeEnabled
    val indices = ArrayList<Int>()
    var index = timeline.getNextWindowIndex(currentMediaItemIndex, Player.REPEAT_MODE_OFF, shuffle)
    while (index != C.INDEX_UNSET) {
        if (getMediaItemAt(index).isUserQueueItem) indices += index
        index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
    }
    return indices
}

/**
 * Starts [songs] at [startIndex], replacing the current item and its context. The pending user queue plays
 * right after the new current song, before the rest of [songs]. Always [Player.setMediaItems]: the service
 * builds the shuffle order there.
 */
internal fun Player.playKeepingUserQueue(
    songs: List<Song>,
    startIndex: Int,
    toMediaItem: (Song) -> MediaItem = { it.toMediaItem() },
) {
    val start = startIndex.coerceIn(songs.indices)
    val items = songs.map(toMediaItem)
    val queued = userQueueIndices().map(::getMediaItemAt)
    setMediaItems(items.subList(0, start + 1) + queued + items.subList(start + 1, items.size), start, C.TIME_UNSET)
    prepare()
    play()
}

/**
 * Appends [songs] behind the last pending queued song. On an empty player the first song starts
 * and the rest become the user queue.
 */
internal fun Player.addToUserQueue(songs: List<Song>, toMediaItem: (Song) -> MediaItem = { it.toMediaItem() }) {
    if (songs.isEmpty()) return
    if (mediaItemCount == 0) {
        val items = songs.mapIndexed { i, song -> toMediaItem(song).let { if (i == 0) it else it.asUserQueueItem() } }
        setMediaItems(items, 0, C.TIME_UNSET)
        prepare()
        play()
        return
    }
    val insertIndex = (userQueueIndices().lastOrNull() ?: currentMediaItemIndex) + 1
    addMediaItems(insertIndex, songs.map { toMediaItem(it).asUserQueueItem() })
}

/**
 * Player indices of every user-queued entry except the one at [currentIndex], highest first, so removing them
 * one by one never shifts an index that is still to be removed.
 */
internal fun userQueueIndicesToClear(entries: List<QueueEntry>, currentIndex: Int): List<Int> =
    entries.filter { it.userQueued && it.index != currentIndex }.map { it.index }.sortedDescending()

/**
 * Contiguous runs of [indices], highest run first, so removing them in this order never shifts a run still to remove.
 */
internal fun descendingRanges(indices: List<Int>): List<IntRange> {
    val ranges = ArrayList<IntRange>()
    var run: IntRange? = null
    for (index in indices.distinct().sortedDescending()) {
        val open = run
        run = if (open != null && index == open.first - 1) {
            index..open.last
        } else {
            if (open != null) ranges += open
            index..index
        }
    }
    run?.let { ranges += it }
    return ranges
}

/**
 * Removes every user-queued item except the current one, one [Player.removeMediaItems] call per contiguous run, so
 * observers see few intermediate queues. Playback, shuffle order and repeat mode carry on.
 */
internal fun Player.clearUserQueue() {
    descendingRanges(userQueueIndicesToClear(queueEntries(), currentMediaItemIndex))
        .forEach { removeMediaItems(it.first, it.last + 1) }
}
