package com.thelukez.unsalted.playback

import android.util.Log
import androidx.media3.common.Player
import com.thelukez.unsalted.data.repository.PlaybackStateRepository
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.SavedQueue
import com.thelukez.unsalted.domain.playback.SavedQueueItem
import com.thelukez.unsalted.domain.playback.keepOnly
import com.thelukez.unsalted.domain.playback.playOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The player's queue as stored for restore, or null when nothing in it is a library song. Items keep player
 * order; [SavedQueue.shuffleOrder] is read from the timeline when shuffle is on. Items that are not library
 * songs (non-numeric media ID) are dropped, so indices count library items only.
 */
internal fun Player.toSavedQueue(): SavedQueue? {
    val timeline = currentTimeline
    if (timeline.isEmpty) return null
    val shuffle = shuffleModeEnabled
    val items = List(mediaItemCount) { index ->
        val item = getMediaItemAt(index)
        SavedQueueItem(item.mediaId.toLongOrNull() ?: -1L, item.isUserQueueItem)
    }
    val shuffleOrder = if (shuffle) {
        playOrder(timeline.getFirstWindowIndex(true)) { timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true) }
    } else {
        emptyList()
    }
    return SavedQueue(
        items = items,
        shuffleOrder = shuffleOrder,
        currentIndex = currentMediaItemIndex,
        positionMs = currentPosition.coerceAtLeast(0),
        playMode = PlayMode(shuffle, repeatMode.toRepeatMode()),
    ).keepOnly { it >= 0 }
}

/** Index of the current item among library items only (the numbering of [toSavedQueue]), or null if it is not one. */
private fun Player.currentLibraryIndex(): Int? {
    val current = currentMediaItemIndex
    if (current < 0 || current >= mediaItemCount) return null
    if (getMediaItemAt(current).mediaId.toLongOrNull() == null) return null
    return (0 until current).count { getMediaItemAt(it).mediaId.toLongOrNull() != null }
}

/**
 * Saves the queue, play mode and position so they survive a restart. Main thread only: [mainScope] must be a
 * main-thread scope. All repository calls run in order on one worker in [writeScope] (the app scope), so they
 * outlive the service. Events before [start] are ignored: the restore must not be overwritten by the empty
 * player at service start.
 */
class QueuePersister(
    private val player: Player,
    private val repo: PlaybackStateRepository,
    private val mainScope: CoroutineScope,
    writeScope: CoroutineScope,
) : Player.Listener {
    private sealed interface Write {
        data class Save(val queue: SavedQueue) : Write
        data class Position(val currentIndex: Int, val positionMs: Long) : Write
        data object Clear : Write
    }

    private val writes = Channel<Write>(Channel.UNLIMITED)
    private var started = false
    private var released = false
    private var seekSeen = false
    private var queueJob: Job? = null
    private var ticker: Job? = null

    /** What the database holds, as far as this persister knows. Null when nothing is known to be saved. */
    private var lastSaved: SavedQueue? = null
    private var lastWasClear = false

    /** The last position sent since the last queue write. A seek and its item transition can arrive as two batches. */
    private var lastPositionWrite: Pair<Int, Long>? = null

    init {
        writeScope.launch {
            for (write in writes) {
                try {
                    when (write) {
                        is Write.Save -> repo.save(write.queue)
                        is Write.Position -> repo.savePosition(write.currentIndex, write.positionMs)
                        Write.Clear -> repo.clear()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not save the playback state", e)
                }
            }
        }
        player.addListener(this)
    }

    fun start() {
        if (started || released) return
        started = true
        if (player.mediaItemCount > 0) commitQueue()
        if (player.isPlaying) startTicker()
    }

    fun release() {
        if (released) return
        released = true
        player.removeListener(this)
        ticker?.cancel()
        ticker = null
        if (started) {
            if (queueJob?.isActive == true) {
                queueJob?.cancel()
                commitQueue()
            }
            writePosition()
        }
        queueJob = null
        writes.close()
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
            seekSeen = true
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        val seeked = seekSeen
        seekSeen = false
        if (!started || released) return

        if (events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED,
            )
        ) {
            if (player.mediaItemCount > 0) {
                queueJob?.cancel()
                queueJob = mainScope.launch {
                    delay(QUEUE_DEBOUNCE_MS)
                    commitQueue()
                }
            } else if (events.contains(Player.EVENT_TIMELINE_CHANGED)) {
                // A cleared queue is saved at once: a Bluetooth resume within the debounce would bring the old one
                // back.
                queueJob?.cancel()
                commitQueue()
            }
            // Else only the shuffle or repeat mode changed on an empty player (a resumption setting it before
            // Media3 sets the items): there is no queue to save, and the saved one must stay.
        }

        if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
            if (player.isPlaying) startTicker() else ticker?.cancel()
        }

        val paused = events.contains(Player.EVENT_IS_PLAYING_CHANGED) && !player.isPlaying
        if (paused || seeked || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) writePosition()
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = mainScope.launch {
            while (true) {
                delay(POSITION_INTERVAL_MS)
                writePosition()
            }
        }
    }

    /**
     * Writes the queue as the player holds it now: nothing when it matches what is saved, only the position
     * when just the current index or position differ, the whole queue otherwise, a clear for an empty player.
     */
    private fun commitQueue() {
        val snapshot = player.toSavedQueue()
        if (snapshot == null) {
            if (!lastWasClear) writes.trySend(Write.Clear)
            lastWasClear = true
            lastSaved = null
            lastPositionWrite = null
            return
        }
        val saved = lastSaved
        if (saved != null && snapshot.withoutPosition() == saved.withoutPosition()) {
            if (snapshot.currentIndex != saved.currentIndex || snapshot.positionMs != saved.positionMs) {
                writes.trySend(Write.Position(snapshot.currentIndex, snapshot.positionMs))
            }
        } else {
            writes.trySend(Write.Save(snapshot))
        }
        lastSaved = snapshot
        lastWasClear = false
        lastPositionWrite = null
    }

    /**
     * Skipped while a queue write is pending: the database may still hold the old queue, and that write carries the
     * position.
     */
    private fun writePosition() {
        if (queueJob?.isActive == true) return
        val index = player.currentLibraryIndex() ?: return
        val positionMs = player.currentPosition.coerceAtLeast(0)
        if (lastPositionWrite == index to positionMs) return
        lastPositionWrite = index to positionMs
        writes.trySend(Write.Position(index, positionMs))
        lastSaved = lastSaved?.copy(currentIndex = index, positionMs = positionMs)
    }

    private fun SavedQueue.withoutPosition() = copy(currentIndex = 0, positionMs = 0)

    private companion object {
        const val TAG = "QueuePersister"
        const val QUEUE_DEBOUNCE_MS = 1_000L
        const val POSITION_INTERVAL_MS = 10_000L
    }
}
