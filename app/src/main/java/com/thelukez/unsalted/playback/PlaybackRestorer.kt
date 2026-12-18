package com.thelukez.unsalted.playback

import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.ListenableFuture
import com.thelukez.unsalted.data.repository.PlaybackStateRepository
import com.thelukez.unsalted.data.repository.RestorableQueue
import com.thelukez.unsalted.domain.playback.startPositionFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/** The saved queue as player items, in saved order; songs added with "Add to queue" keep their flag. */
fun RestorableQueue.toMediaItems(): List<MediaItem> =
    songs.mapIndexed { i, song ->
        val item = song.toMediaItem()
        if (queue.items[i].userQueued) item.asUserQueueItem() else item
    }

/**
 * Puts the saved queue back into the player: on service start through [restoreInto], or when a controller
 * (Bluetooth, the system resume card) asks to resume through [resumption]. Only the first of the two to run
 * uses the shared start load ([loaded]); every later [resumption] reads what is saved at that moment. In the
 * service, [restoreInto] runs synchronously in onCreate, so it is normally that first consumer. [scope] must be
 * a main-thread scope with a supervisor job (the service scope): the player is touched there, and a failed
 * resumption future must not cancel it.
 */
class PlaybackRestorer(
    private val repo: PlaybackStateRepository,
    private val scope: CoroutineScope,
) {
    /**
     * The saved queue at service start, or null when nothing is saved or the load failed. Loaded once, on first
     * use, and shared by [restoreInto] and the first [resumption]. A later resumption loads afresh: by then the
     * persister has saved over (or cleared) what was there at start.
     */
    val loaded: Deferred<RestorableQueue?> = scope.async(start = CoroutineStart.LAZY) { loadOrNull() }

    /** True once [restoreInto] or a [resumption] has used [loaded]. Main thread only. */
    private var startLoadTaken = false

    /** True once a for-playback resumption was answered: Media3 sets the items itself, maybe after a restore ran. */
    private var resumedForPlayback = false

    /** The answered for-playback resumption whose items Media3 has not set yet; null when none is waiting. */
    private var pendingResume: PendingResume? = null

    private class PendingResume(val previousRepeat: Int, val previousShuffle: Boolean, val listener: Player.Listener)

    /**
     * Restores the saved queue into an empty [player], idle at the saved item and position: never prepares,
     * so there is no notification until play. Does nothing when nothing is saved, the player already has items,
     * or a for-playback resumption was answered (Media3 is about to set its items; a restore in between would
     * use up the armed order). A failed load counts as nothing saved, so this never throws for it.
     */
    suspend fun restoreInto(player: ShufflingPlayer) {
        startLoadTaken = true
        val restorable = loaded.await() ?: return
        if (player.mediaItemCount > 0 || resumedForPlayback) return
        player.applySavedPlayMode(restorable)
        player.setMediaItems(restorable.toMediaItems(), restorable.queue.currentIndex, restorable.startPositionMs())
    }

    /**
     * The saved queue for Media3 playback resumption; fails with [UnsupportedOperationException] when nothing
     * is saved. With [isForPlayback] false (the system resume card at boot) it holds only the current item and
     * leaves the player alone. With [isForPlayback] true it holds the whole queue, and the player gets the saved
     * repeat and shuffle modes and the saved order armed for the `setMediaItems` Media3 calls next.
     * Only the first use shares the start load ([loaded]); every later call reads what is saved now.
     */
    fun resumption(
        player: ShufflingPlayer,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val useStartLoad = !startLoadTaken
        startLoadTaken = true
        return scope.future { answerResumption(player, isForPlayback, useStartLoad) }
    }

    private suspend fun answerResumption(
        player: ShufflingPlayer,
        isForPlayback: Boolean,
        useStartLoad: Boolean,
    ): MediaSession.MediaItemsWithStartPosition {
        val restorable = (if (useStartLoad) loaded.await() else loadOrNull())
            ?: throw UnsupportedOperationException("Nothing saved to resume")
        val items = restorable.toMediaItems()
        val currentIndex = restorable.queue.currentIndex
        val positionMs = restorable.startPositionMs()
        if (isForPlayback) {
            watchPendingResume(player)
            player.applySavedPlayMode(restorable)
            resumedForPlayback = true
            return MediaSession.MediaItemsWithStartPosition(items, currentIndex, positionMs)
        }
        return MediaSession.MediaItemsWithStartPosition(listOf(items[currentIndex]), 0, positionMs)
    }

    /**
     * Undoes an answered for-playback resumption whose items never arrived: the player gets its previous repeat
     * and shuffle mode back (changing shuffle drops the armed order), and the start restore is no longer
     * skipped. If the player is still empty, that restore runs again now, because the one at service start
     * already returned. Does nothing once the items were set. Main thread only.
     */
    fun abortPendingResumption(player: ShufflingPlayer) {
        val pending = pendingResume ?: return
        pendingResume = null
        player.removeListener(pending.listener)
        if (player.shuffleModeEnabled != pending.previousShuffle) player.shuffleModeEnabled = pending.previousShuffle
        player.repeatMode = pending.previousRepeat
        resumedForPlayback = false
        if (player.mediaItemCount == 0) {
            scope.launch {
                try {
                    restoreInto(player)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not restore the saved queue after a dropped resumption", e)
                }
            }
        }
    }

    /**
     * Remembers the play mode before a resumption changes it. Media3 sets the items after the answer; once
     * they arrive the mode is final. If they do not arrive within [RESUME_APPLY_TIMEOUT_MS], the resumption
     * was dropped and is aborted.
     */
    private fun watchPendingResume(player: ShufflingPlayer) {
        val earlier = pendingResume
        earlier?.let { player.removeListener(it.listener) }
        val listener = object : Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (timeline.isEmpty) return
                player.removeListener(this)
                pendingResume = null
            }
        }
        // A second answer before the first was applied keeps the mode from before the first.
        val pending = PendingResume(
            earlier?.previousRepeat ?: player.repeatMode,
            earlier?.previousShuffle ?: player.shuffleModeEnabled,
            listener,
        )
        pendingResume = pending
        player.addListener(listener)
        scope.launch {
            delay(RESUME_APPLY_TIMEOUT_MS)
            if (pendingResume === pending) abortPendingResumption(player)
        }
    }

    /** A failed load is logged and counts as nothing saved. */
    private suspend fun loadOrNull(): RestorableQueue? =
        try {
            repo.loadRestorable()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load the saved queue", e)
            null
        }

    /** Repeat, then shuffle, then the order: switching shuffle drops an armed order. */
    private fun ShufflingPlayer.applySavedPlayMode(restorable: RestorableQueue) {
        val queue = restorable.queue
        repeatMode = queue.playMode.repeat.toPlayerRepeatMode()
        shuffleModeEnabled = queue.playMode.shuffle
        if (queue.playMode.shuffle && queue.shuffleOrder.isNotEmpty()) {
            useOrderOnNextSet(restorable.songs.map { it.id.toString() }, queue.shuffleOrder.toIntArray())
        }
    }

    private fun RestorableQueue.startPositionMs(): Long =
        startPositionFor(queue.positionMs, songs[queue.currentIndex].durationMs)

    private companion object {
        const val TAG = "PlaybackRestorer"
        const val RESUME_APPLY_TIMEOUT_MS = 10_000L
    }
}
