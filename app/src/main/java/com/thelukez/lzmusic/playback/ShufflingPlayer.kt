package com.thelukez.lzmusic.playback

import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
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
 * Next while repeating one song switches to repeat all first, so the player moves on and wraps at the end.
 * Previous and the automatic advance at the end of a song are untouched.
 * After a context starts (or shuffle is switched on) the order is checked again on every timeline change until
 * the player leaves the item it started on: whatever else touches the order in between (an asynchronous
 * timeline update, a late command), the current item stays first.
 * A restore arms a saved order with [useOrderOnNextSet]; the next [setMediaItems] takes it instead of reshuffling.
 */
class ShufflingPlayer(
    private val exo: ExoPlayer,
    private val random: Random = Random.Default,
) : ForwardingPlayer(exo) {

    /** True from a reshuffle until the current item changes; see [keepCurrentFirst]. */
    private var orderGuardActive = false

    /** Media IDs and play order armed by [useOrderOnNextSet]; null when nothing is armed. */
    private var armedOrder: Pair<List<String>, IntArray>? = null

    init {
        exo.addListener(object : Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) = keepCurrentFirst()

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                orderGuardActive = false
            }
        })
    }

    override fun setMediaItems(mediaItems: List<MediaItem>) {
        val armed = takeArmedOrder(mediaItems)
        super.setMediaItems(mediaItems)
        if (armed != null) useOrder(armed) else reshuffleFromCurrent()
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, resetPosition: Boolean) {
        val armed = takeArmedOrder(mediaItems)
        super.setMediaItems(mediaItems, resetPosition)
        if (armed != null) useOrder(armed) else reshuffleFromCurrent()
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
        val armed = takeArmedOrder(mediaItems)
        super.setMediaItems(mediaItems, startIndex, startPositionMs)
        if (armed != null) useOrder(armed) else reshuffleFromCurrent()
    }

    /**
     * ExoPlayer derives the Next commands from "has a next item", which ignores wrapping and is false at the
     * last item with repeat one. Controllers and the session check the command before they call
     * [seekToNextMediaItem], so without this the Next override never runs there.
     */
    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        if (exo.repeatMode != Player.REPEAT_MODE_ONE || mediaItemCount == 0 || isPlayingAd) return commands
        return commands.buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    /**
     * ExoPlayer only reports its own command set, and does not report a change that only our extra Next
     * commands see (repeat one switched on at the last item). Each listener gets a [CommandsRelay] that
     * re-sends [getAvailableCommands] after every event batch when the listener's last known set is stale.
     */
    private val relays = HashMap<Player.Listener, CommandsRelay>()

    override fun addListener(listener: Player.Listener) {
        super.addListener(listener)
        if (relays.containsKey(listener)) return
        // Added after the forwarding wrapper, so it sees each event batch after the listener did.
        relays[listener] = CommandsRelay(listener).also { exo.addListener(it) }
    }

    override fun removeListener(listener: Player.Listener) {
        super.removeListener(listener)
        relays.remove(listener)?.let { exo.removeListener(it) }
    }

    private inner class CommandsRelay(private val target: Player.Listener) : Player.Listener {
        private var known = availableCommands

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            known = availableCommands
        }

        override fun onEvents(player: Player, events: Player.Events) {
            val current = availableCommands
            if (current == known) return
            known = current
            target.onAvailableCommandsChanged(current)
        }
    }

    override fun seekToNext() {
        leaveRepeatOne()
        super.seekToNext()
    }

    override fun seekToNextMediaItem() {
        leaveRepeatOne()
        super.seekToNextMediaItem()
    }

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        armedOrder = null
        val wasEnabled = exo.shuffleModeEnabled
        super.setShuffleModeEnabled(shuffleModeEnabled)
        if (shuffleModeEnabled && !wasEnabled) reshuffleFromCurrent()
    }

    override fun addMediaItem(mediaItem: MediaItem) = addMediaItems(listOf(mediaItem))

    override fun addMediaItem(index: Int, mediaItem: MediaItem) = addMediaItems(index, listOf(mediaItem))

    override fun addMediaItems(mediaItems: List<MediaItem>) = addMediaItems(mediaItemCount, mediaItems)

    override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) {
        armedOrder = null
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

    // Any other change to the item list drops an armed order, so it can never hit an unrelated list.

    override fun setMediaItem(mediaItem: MediaItem) {
        armedOrder = null
        super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        armedOrder = null
        super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        armedOrder = null
        super.setMediaItem(mediaItem, resetPosition)
    }

    override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
        armedOrder = null
        super.moveMediaItem(currentIndex, newIndex)
    }

    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        armedOrder = null
        super.moveMediaItems(fromIndex, toIndex, newIndex)
    }

    override fun replaceMediaItem(index: Int, mediaItem: MediaItem) = replaceMediaItems(index, index + 1, listOf(mediaItem))

    /**
     * Keeps the play order. ExoPlayer updates items in place when the URI stays the same, but otherwise adds
     * the new items and removes the old ones, which puts them at random shuffle positions. When the item count
     * does not change, the order from before is applied again.
     */
    override fun replaceMediaItems(fromIndex: Int, toIndex: Int, mediaItems: List<MediaItem>) {
        armedOrder = null
        val order = currentShuffleOrder()
        val count = mediaItemCount
        super.replaceMediaItems(fromIndex, toIndex, mediaItems)
        if (exo.shuffleModeEnabled && mediaItemCount == count && order.size == count) {
            exo.setShuffleOrder(DefaultShuffleOrder(order, random.nextLong()))
        }
    }

    override fun removeMediaItem(index: Int) {
        armedOrder = null
        super.removeMediaItem(index)
    }

    override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
        armedOrder = null
        super.removeMediaItems(fromIndex, toIndex)
    }

    override fun clearMediaItems() {
        armedOrder = null
        super.clearMediaItems()
    }

    /**
     * Arms a saved play order for the next [setMediaItems] (any overload), once: that call applies [order]
     * instead of reshuffling, but only if its items' media IDs equal [mediaIds] and [order] is a permutation of
     * their indices; otherwise it reshuffles as usual. Any other change to the item list, or to shuffle mode,
     * drops the armed order. Arm it after setting shuffle mode.
     */
    fun useOrderOnNextSet(mediaIds: List<String>, order: IntArray) {
        armedOrder = mediaIds.toList() to order.copyOf()
    }

    /** Clears the armed order and returns it if it fits [mediaItems]. */
    private fun takeArmedOrder(mediaItems: List<MediaItem>): IntArray? {
        val (ids, order) = armedOrder ?: return null
        armedOrder = null
        if (mediaItems.size != ids.size || mediaItems.indices.any { mediaItems[it].mediaId != ids[it] }) return null
        if (order.sorted() != mediaItems.indices.toList()) return null
        return order
    }

    /** The order is the saved one, not "current first", so the guard is switched off before it is set. */
    private fun useOrder(order: IntArray) {
        orderGuardActive = false
        exo.setShuffleOrder(DefaultShuffleOrder(order, random.nextLong()))
    }

    /**
     * Moves the entry at [fromPosition] to [toPosition] in the shuffle order (0 is the first item, played items
     * included), so the play order becomes the dragged list. The item list, the current item and its position
     * stay as they are. Does nothing unless shuffle is on and both positions are inside the order.
     * The order guard is switched off first: the dragged order is the user's, even when it no longer starts with
     * the current item, and a pending guard check must not reshuffle it.
     */
    fun moveInPlayOrder(fromPosition: Int, toPosition: Int) {
        armedOrder = null
        if (!exo.shuffleModeEnabled) return
        val order = currentShuffleOrder()
        if (fromPosition !in order.indices || toPosition !in order.indices || fromPosition == toPosition) return
        orderGuardActive = false
        val list = order.toMutableList()
        list.add(toPosition, list.removeAt(fromPosition))
        exo.setShuffleOrder(DefaultShuffleOrder(list.toIntArray(), random.nextLong()))
    }

    private fun leaveRepeatOne() {
        if (mediaItemCount > 0 && exo.repeatMode == Player.REPEAT_MODE_ONE) exo.repeatMode = Player.REPEAT_MODE_ALL
    }

    private fun keepCurrentFirst() {
        if (!orderGuardActive || !exo.shuffleModeEnabled || mediaItemCount == 0) return
        if (exo.shuffleOrder.firstIndex != currentMediaItemIndex) reshuffleFromCurrent()
    }

    private fun reshuffleFromCurrent() {
        if (!exo.shuffleModeEnabled || mediaItemCount == 0) return
        orderGuardActive = true
        val current = currentMediaItemIndex
        val queued = (current + 1 until mediaItemCount).filter { getMediaItemAt(it).isUserQueueItem }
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
