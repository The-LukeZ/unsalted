package com.thelukez.unsalted.playback

import androidx.lifecycle.DefaultLifecycleObserver
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SleepTimerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class PlayerState(
    val isConnected: Boolean = false,
    val current: QueueItem? = null,
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0,
    val playMode: PlayMode = PlayMode(),
)

/**
 * The current song as it was when [PlayerConnection.holdForEdit] ran: [index] is its player index, [wasPlaying]
 * whether playback should resume after the edit (a paused song is held too and is opened again paused).
 */
data class EditHold(
    val songId: Long,
    val index: Int,
    val positionMs: Long,
    val wasPlaying: Boolean,
)

/**
 * [index] is the media item index in the player. [userQueued]: added with "Add to queue", not from the playing context.
 */
data class QueueEntry(val index: Int, val item: QueueItem, val userQueued: Boolean = false)

/**
 * The UI's only way to reach the player. Connects while the app is visible (lifecycle observer);
 * state flows keep their last values across disconnects.
 */
interface PlayerConnection : DefaultLifecycleObserver {
    val state: StateFlow<PlayerState>

    /** In play order: shuffle order when shuffled, starting from the first item. */
    val queue: StateFlow<List<QueueEntry>>

    /** The service's audio session id, for the phone's equalizer; null while disconnected or unknown. */
    val audioSessionId: StateFlow<Int?>

    /** The service's sleep timer; keeps its last value while disconnected. */
    val sleepTimer: StateFlow<SleepTimerState>

    /** Emits every 250 ms while playing, once otherwise. */
    fun positionMs(): Flow<Long>

    fun playSongs(songs: List<Song>, startIndex: Int)
    fun shuffleSongs(songs: List<Song>)
    fun addToQueue(songs: List<Song>)

    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun setShuffle(enabled: Boolean)
    fun setRepeat(mode: RepeatMode)

    /** Queue operations take player indices ([QueueEntry.index]). */
    fun playQueueIndex(index: Int)
    fun moveQueueItem(from: Int, to: Int)

    /**
     * Shuffled only: moves the item at player index [fromIndex] to where the item at [toIndex] is in the play
     * order, which changes the shuffle order, not the item list. Both are player indices ([QueueEntry.index]),
     * not [queue] list positions: the list skips items that are not library songs.
     */
    fun moveInPlayOrder(fromIndex: Int, toIndex: Int)
    fun removeQueueItem(index: Int)

    /**
     * Removes every user-queued song except the one playing; the playing context stays as it is. Returns false
     * when there is no controller connection (nothing was sent).
     */
    fun clearUserQueue(): Boolean

    /** Replaces any running timer. */
    fun startSleepTimer(durationMs: Long)
    fun startSleepTimerEndOfTrack()
    fun cancelSleepTimer()

    /**
     * Before a tag write: if connected and [songId] is the current song and the player is prepared (buffering or
     * ready, playing or paused), remembers where it was, then pauses and stops the player. A paused ExoPlayer keeps
     * buffering and a seek re-reads the file, so a paused song is stopped too. Only for a playing song this waits
     * until the player reports idle, at most 2 s, then returns the hold even if it is not idle yet; a paused song
     * is not waited for. The controller reports idle at once, so this does not prove the service's player has
     * closed the file: it may still be reading for a moment, which at worst gives a read error in a stopped
     * player (the writer verifies what it wrote). Returns null at once when disconnected, when another song is
     * current, or when the player is idle or ended (it reads nothing); it never waits for a connection. Only the
     * current item is held: a prefetched next item keeps its file open, which at worst gives a read error and
     * the error-skip.
     */
    suspend fun holdForEdit(songId: Long): EditHold?

    /**
     * After a tag write: replaces every queue item of [songs] with its updated metadata, keeping the
     * user-queue flag and the play order, then resumes [hold] (prepare, seek to its index and position,
     * play only if it was playing, so a paused song stays paused). Pass an empty [songs] to only resume. While
     * disconnected both are kept and applied on the next successful connect, so a held song does not stay
     * stopped; a kept hold older than a short window is dropped instead, so a much later app open never starts
     * playback.
     */
    suspend fun refreshSongs(songs: List<Song>, hold: EditHold?)
}
