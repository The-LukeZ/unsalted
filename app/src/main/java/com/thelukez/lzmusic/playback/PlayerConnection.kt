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
}
