package com.thelukez.lzmusic.playback

import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import com.thelukez.lzmusic.domain.playback.insertIntoShuffleOrder
import com.thelukez.lzmusic.domain.playback.insertIntoShuffleOrderAfterQueue
import com.thelukez.lzmusic.domain.playback.shuffledStartingWith
import kotlin.random.Random

/**
 * Keeps the shuffle order what the UI promises: the current item first, then the user queue (items flagged
 * with [asUserQueueItem]) in the order it was added, then the shuffled rest. Other inserts right after the
 * current item play next, anything else plays last. ExoPlayer's own order is random on insert and has no
 * start item.
 * [ForwardingPlayer] has no shuffle-order API, so the order is read and written on [exo] directly.
 */
class ShufflingPlayer(
    private val exo: ExoPlayer,
    private val random: Random = Random.Default,
) : ForwardingPlayer(exo) {

    override fun setMediaItems(mediaItems: List<MediaItem>) {
        super.setMediaItems(mediaItems)
        reshuffleFromCurrent()
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, resetPosition: Boolean) {
        super.setMediaItems(mediaItems, resetPosition)
        reshuffleFromCurrent()
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
        super.setMediaItems(mediaItems, startIndex, startPositionMs)
        reshuffleFromCurrent()
    }

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        val wasEnabled = exo.shuffleModeEnabled
        super.setShuffleModeEnabled(shuffleModeEnabled)
        if (shuffleModeEnabled && !wasEnabled) reshuffleFromCurrent()
    }

    override fun addMediaItem(mediaItem: MediaItem) = addMediaItems(listOf(mediaItem))

    override fun addMediaItem(index: Int, mediaItem: MediaItem) = addMediaItems(index, listOf(mediaItem))

    override fun addMediaItems(mediaItems: List<MediaItem>) = addMediaItems(mediaItemCount, mediaItems)

    override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) {
        if (!exo.shuffleModeEnabled || mediaItems.isEmpty()) {
            super.addMediaItems(index, mediaItems)
            return
        }
        val insertIndex = index.coerceIn(0, mediaItemCount)
        val current = currentMediaItemIndex
        val order = if (mediaItems.all { it.isUserQueueItem }) {
            insertIntoShuffleOrderAfterQueue(
                order = currentShuffleOrder(),
                currentIndex = current,
                insertIndex = insertIndex,
                insertCount = mediaItems.size,
                isQueued = { getMediaItemAt(it).isUserQueueItem },
            )
        } else {
            insertIntoShuffleOrder(
                order = currentShuffleOrder(),
                currentIndex = current,
                insertIndex = insertIndex,
                insertCount = mediaItems.size,
                afterCurrent = insertIndex == current + 1,
            )
        }
        super.addMediaItems(insertIndex, mediaItems)
        exo.setShuffleOrder(DefaultShuffleOrder(order, random.nextLong()))
    }

    private fun reshuffleFromCurrent() {
        if (!exo.shuffleModeEnabled || mediaItemCount == 0) return
        val current = currentMediaItemIndex
        val queued = (current + 1 until mediaItemCount).takeWhile { getMediaItemAt(it).isUserQueueItem }
        val order = shuffledStartingWith(mediaItemCount, current, random, queued)
        exo.setShuffleOrder(DefaultShuffleOrder(order, random.nextLong()))
    }

    private fun currentShuffleOrder(): IntArray {
        val shuffleOrder = exo.shuffleOrder
        val order = ArrayList<Int>(shuffleOrder.length)
        var index = shuffleOrder.firstIndex
        while (index != C.INDEX_UNSET) {
            order += index
            index = shuffleOrder.getNextIndex(index)
        }
        return order.toIntArray()
    }
}
