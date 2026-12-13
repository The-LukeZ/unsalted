package com.thelukez.lzmusic.playback

import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.ListenableFuture
import com.thelukez.lzmusic.data.repository.PlaybackStateRepository
import com.thelukez.lzmusic.data.repository.RestorableQueue
import com.thelukez.lzmusic.domain.playback.startPositionFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.guava.future

/** The saved queue as player items, in saved order; songs added with "Add to queue" keep their flag. */
fun RestorableQueue.toMediaItems(): List<MediaItem> =
    songs.mapIndexed { i, song -> song.toMediaItem().let { if (queue.items[i].userQueued) it.asUserQueueItem() else it } }

/**
 * Puts the saved queue back into the player: on service start through [restoreInto], or when a controller
 * (Bluetooth, the system resume card) asks to resume through [resumption]. Both share one load of the saved
 * state. [scope] must be a main-thread scope with a supervisor job (the service scope): the player is touched
 * there, and a failed resumption future must not cancel it.
 */
class PlaybackRestorer(
    private val repo: PlaybackStateRepository,
    private val scope: CoroutineScope,
) {
    /** The saved queue, or null when nothing is saved or the load failed. Loaded once, on first use. */
    val loaded: Deferred<RestorableQueue?> = scope.async(start = CoroutineStart.LAZY) {
        try {
            repo.loadRestorable()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load the saved queue", e)
            null
        }
    }

    /** True once a for-playback resumption was answered: Media3 sets the items itself, maybe after a restore ran. */
    private var resumedForPlayback = false

    /**
     * Restores the saved queue into an empty [player], idle at the saved item and position: never prepares,
     * so there is no notification until play. Does nothing when nothing is saved, the player already has items,
     * or a for-playback resumption was answered (Media3 is about to set its items; a restore in between would
     * use up the armed order). A failed load counts as nothing saved, so this never throws for it.
     */
    suspend fun restoreInto(player: ShufflingPlayer) {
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
     */
    fun resumption(
        player: ShufflingPlayer,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
        val restorable = loaded.await() ?: throw UnsupportedOperationException("Nothing saved to resume")
        val items = restorable.toMediaItems()
        val currentIndex = restorable.queue.currentIndex
        val positionMs = restorable.startPositionMs()
        if (isForPlayback) {
            player.applySavedPlayMode(restorable)
            resumedForPlayback = true
            MediaSession.MediaItemsWithStartPosition(items, currentIndex, positionMs)
        } else {
            MediaSession.MediaItemsWithStartPosition(listOf(items[currentIndex]), 0, positionMs)
        }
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
    }
}
