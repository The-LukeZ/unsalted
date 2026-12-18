package com.thelukez.unsalted.playback

import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import com.thelukez.unsalted.domain.playback.insertIntoShuffleOrder
import com.thelukez.unsalted.domain.playback.insertIntoShuffleOrderAfterQueue
import com.thelukez.unsalted.domain.playback.remapOrderAfterMove
import com.thelukez.unsalted.domain.playback.shuffledStartingWith
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import kotlin.random.Random

/**
 * Keeps the shuffle order what the UI promises: the current item first, then the user queue (items flagged
 * with [asUserQueueItem]) in the order it was added, then the shuffled rest. Other inserts play last.
 * ExoPlayer's own order is random on insert and has no start item.
 * [ForwardingPlayer] has no shuffle-order API, so the order is read and written on [exo] directly.
 * Moving items keeps the play order: ExoPlayer inserts the moved items at random shuffle positions, so the order
 * from before is renumbered and set again.
 * Next while repeating one song switches to repeat all first, so the player moves on and wraps at the end.
 * Previous and the automatic advance at the end of a song are untouched.
 * After a context starts (or shuffle is switched on) the order is checked again on every timeline change until
 * the player leaves the item it started on: whatever else touches the order in between (an asynchronous
 * timeline update, a late command), the current item stays first. This guard is speculative: it was added
 * against a suspected race and stays armed until the first media item transition, so a queue that never
 * changes item (one song) keeps it armed.
 * A restore arms a saved order with [useOrderOnNextSet]; the next [setMediaItems] takes it instead of reshuffling.
 */
class ShufflingPlayer(
    private val exo: ExoPlayer,
    private val random: Random = Random.Default,
) : ForwardingPlayer(exo) {

    /** True from a reshuffle until the first media item transition; speculative, see the class comment. */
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
        if (armed != null) useOrder(armed) else reshuffleFromCurrent(keepPlayOrder = false)
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, resetPosition: Boolean) {
        val armed = takeArmedOrder(mediaItems)
        super.setMediaItems(mediaItems, resetPosition)
        if (armed != null) useOrder(armed) else reshuffleFromCurrent(keepPlayOrder = false)
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
        val armed = takeArmedOrder(mediaItems)
        super.setMediaItems(mediaItems, startIndex, startPositionMs)
        if (armed != null) useOrder(armed) else reshuffleFromCurrent(keepPlayOrder = false)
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
     * The listener itself is wrapped by [withAugmentedCommands], so what ExoPlayer reports is replaced by the
     * augmented set before it is delivered: the listener never sees the raw one.
     */
    private val relays = HashMap<Player.Listener, Pair<Player.Listener, CommandsRelay>>()

    override fun addListener(listener: Player.Listener) {
        if (relays.containsKey(listener)) return
        val augmented = withAugmentedCommands(listener)
        super.addListener(augmented)
        // Added after the forwarding wrapper, so it sees each event batch after the listener did.
        val relay = CommandsRelay(listener).also { exo.addListener(it) }
        relays[listener] = augmented to relay
    }

    override fun removeListener(listener: Player.Listener) {
        val (augmented, relay) = relays.remove(listener) ?: return
        super.removeListener(augmented)
        exo.removeListener(relay)
    }

    /**
     * Passes every callback on to [target], except that a command set change carries [getAvailableCommands].
     * A dynamic proxy: Kotlin's `by` does not delegate the default methods of a Java interface, and
     * [Player.Listener] has nothing but default methods, so a hand-written wrapper would also have to list every
     * callback that Media3 adds later.
     */
    private fun withAugmentedCommands(target: Player.Listener): Player.Listener =
        Proxy.newProxyInstance(
            Player.Listener::class.java.classLoader,
            arrayOf(Player.Listener::class.java),
        ) { proxy, method, args ->
            when {
                method.declaringClass == Any::class.java -> when (method.name) {
                    "equals" -> proxy === args[0]
                    "hashCode" -> System.identityHashCode(proxy)
                    else -> "ShufflingPlayer.augmentedListener($target)"
                }
                method.name == "onAvailableCommandsChanged" && args?.singleOrNull() is Player.Commands ->
                    target.onAvailableCommandsChanged(availableCommands)
                else -> try {
                    method.invoke(target, *(args ?: emptyArray()))
                } catch (e: InvocationTargetException) {
                    throw e.targetException
                }
            }
        } as Player.Listener

    private inner class CommandsRelay(private val target: Player.Listener) : Player.Listener {
        private var known = availableCommands

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            // The listener got the augmented set for this change from [AugmentedCommands].
            known = this@ShufflingPlayer.availableCommands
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
        if (shuffleModeEnabled && !wasEnabled) reshuffleFromCurrent(keepPlayOrder = false)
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
        if (mediaItemCount == 0) {
            // ExoPlayer's order for the new items is random and has no start item.
            super.addMediaItems(index, mediaItems)
            reshuffleFromCurrent(keepPlayOrder = false)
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
                insertIndex = insertIndex,
                insertCount = mediaItems.size,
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

    override fun moveMediaItem(currentIndex: Int, newIndex: Int) =
        moveMediaItems(currentIndex, currentIndex + 1, newIndex)

    /**
     * Keeps the play order: ExoPlayer puts the moved items at random shuffle positions, so the order from before
     * is renumbered for the new indices and set again.
     */
    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        armedOrder = null
        val order = if (exo.shuffleModeEnabled) currentShuffleOrder() else null
        val count = mediaItemCount
        super.moveMediaItems(fromIndex, toIndex, newIndex)
        if (order == null || order.size != count || mediaItemCount != count) return
        // ExoPlayer clamps the range and the target like this, and does nothing when there is nothing to move.
        val to = minOf(toIndex, count)
        if (fromIndex >= count || fromIndex == to) return
        val target = minOf(newIndex, count - (to - fromIndex))
        if (target == fromIndex) return
        exo.setShuffleOrder(DefaultShuffleOrder(remapOrderAfterMove(order, fromIndex, to, target), random.nextLong()))
    }

    override fun replaceMediaItem(index: Int, mediaItem: MediaItem) =
        replaceMediaItems(index, index + 1, listOf(mediaItem))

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
     * Moves the item at player index [fromIndex] to where the item at [toIndex] sits in the shuffle order (played
     * items included), so the play order becomes the dragged list. The item list, the current item and its
     * position stay as they are. Does nothing unless shuffle is on and both indices are in the order.
     * The order guard is switched off first: the dragged order is the user's, even when it no longer starts with
     * the current item, and a pending guard check must not reshuffle it.
     */
    fun moveInPlayOrder(fromIndex: Int, toIndex: Int) {
        armedOrder = null
        if (!exo.shuffleModeEnabled) return
        val order = currentShuffleOrder()
        val fromPosition = order.indexOf(fromIndex)
        val toPosition = order.indexOf(toIndex)
        if (fromPosition < 0 || toPosition < 0 || fromPosition == toPosition) return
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
        if (exo.shuffleOrder.firstIndex != currentMediaItemIndex) reshuffleFromCurrent(keepPlayOrder = true)
    }

    /**
     * New shuffle order: the current item, the queued items, the shuffled rest. The queued items are the flagged
     * ones after the current item: in the play order from before when [keepPlayOrder] (they may have been dragged),
     * otherwise in list order (a new list or a switch to shuffle, where ExoPlayer's order is random and unrelated).
     */
    private fun reshuffleFromCurrent(keepPlayOrder: Boolean) {
        if (!exo.shuffleModeEnabled || mediaItemCount == 0) return
        orderGuardActive = true
        val current = currentMediaItemIndex
        val after = if (keepPlayOrder) {
            val previous = currentShuffleOrder()
            val position = previous.indexOf(current)
            if (position < 0) emptyList() else previous.drop(position + 1).filter { it in 0 until mediaItemCount }
        } else {
            (current + 1 until mediaItemCount).toList()
        }
        val queued = after.filter { getMediaItemAt(it).isUserQueueItem }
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
