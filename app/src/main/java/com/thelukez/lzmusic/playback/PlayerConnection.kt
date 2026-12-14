package com.thelukez.lzmusic.playback

import androidx.lifecycle.DefaultLifecycleObserver
import com.thelukez.lzmusic.domain.model.QueueItem
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.playback.PlayMode
import com.thelukez.lzmusic.domain.playback.RepeatMode
import com.thelukez.lzmusic.domain.playback.SleepTimerState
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
 * whether playback should resume after the edit. [stopped] is true when the player was stopped for the write
 * (the song was playing); false when the song was paused and left prepared, so the refresh after the write
 * opens it again.
 */
data class EditHold(
    val songId: Long,
    val index: Int,
    val positionMs: Long,
    val wasPlaying: Boolean,
    val stopped: Boolean = true,
)

/** [index] is the media item index in the player. [userQueued]: added with "Add to queue", not from the playing context. */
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
     * Shuffled only: moves the entry at [fromPosition] to [toPosition] in the play order ([queue] list positions),
     * which changes the shuffle order, not the item list.
     */
    fun moveInPlayOrder(fromPosition: Int, toPosition: Int)
    fun removeQueueItem(index: Int)

    /** Removes every user-queued song except the one playing; the playing context stays as it is. */
    fun clearUserQueue()

    /** Replaces any running timer. */
    fun startSleepTimer(durationMs: Long)
    fun startSleepTimerEndOfTrack()
    fun cancelSleepTimer()

    /**
     * Before a tag write: if connected and [songId] is the current song, remembers where it was. Only while it
     * is playing (play requested, buffering or ready) the player is paused and stopped, and this waits until it
     * reports idle, at most 2 s, then returns the hold even if it is not idle yet ([EditHold.stopped]). The
     * controller reports idle at once, so this does not prove the service's player has closed the file: it may
     * still be reading for a moment, which at worst gives a read error in a stopped player (the writer verifies
     * what it wrote). A paused current song is not stopped, which saves the wait: its player may keep the file
     * open and read ahead into its buffer, and [refreshSongs] then opens it again, dropping whatever was read
     * during the write. Returns null at once when disconnected or when another song is current; it never waits
     * for a connection. Only the current item is held: a prefetched next item keeps its file open, which at
     * worst gives a read error and the error-skip.
     */
    suspend fun holdForEdit(songId: Long): EditHold?

    /**
     * After a tag write: replaces every queue item of [songs] with its updated metadata, keeping the
     * user-queue flag and the play order, then resumes [hold] (prepare, seek to its index and position,
     * play if it was playing). A hold that did not stop the player instead opens its song again at the current
     * position, keeping the play state, if that song is still current and the player is not idle. Pass an empty
     * [songs] to only resume. While disconnected both are kept and
     * applied on the next successful connect, so a held song does not stay stopped; a kept hold older than a
     * short window is dropped instead, so a much later app open never starts playback.
     */
    suspend fun refreshSongs(songs: List<Song>, hold: EditHold?)
}
