package com.thelukez.unsalted.testing

import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.playback.EditHold
import com.thelukez.unsalted.playback.PlayerConnection
import com.thelukez.unsalted.playback.PlayerState
import com.thelukez.unsalted.playback.QueueEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** Records the song lists the UI hands to the player. */
class FakePlayerConnection : PlayerConnection {
    data class PlayCall(val songs: List<Song>, val startIndex: Int)

    data class RefreshCall(val songs: List<Song>, val hold: EditHold?)

    val stateFlow = MutableStateFlow(PlayerState())
    val queueFlow = MutableStateFlow<List<QueueEntry>>(emptyList())
    val audioSessionIdFlow = MutableStateFlow<Int?>(null)
    val sleepTimerFlow = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)

    var lastPlay: PlayCall? = null
    var lastShuffle: List<Song>? = null
    var lastAddToQueue: List<Song>? = null
    var lastSeek: Long? = null
    val repeatCalls = mutableListOf<RepeatMode>()
    val shuffleCalls = mutableListOf<Boolean>()
    var playPauseToggles = 0
    var nexts = 0
    var previouses = 0
    val played = mutableListOf<Int>()
    val moves = mutableListOf<Pair<Int, Int>>()
    val playOrderMoves = mutableListOf<Pair<Int, Int>>()
    val removed = mutableListOf<Int>()
    val sleepTimerStarts = mutableListOf<Long>()
    var sleepTimerEndOfTrackStarts = 0
    var sleepTimerCancels = 0
    var userQueueClears = 0

    /** What [clearUserQueue] reports: false behaves like a connection without a controller. */
    var clearUserQueueResult = true

    /** Song IDs passed to [holdForEdit], and every [refreshSongs] call, in order. */
    val holdRequests = mutableListOf<Long>()
    val refreshes = mutableListOf<RefreshCall>()

    /** The position [holdForEdit] reports for the current song. */
    var positionMsValue = 0L

    /** The clock `startSleepTimer` computes the end time on; tests share it with the ViewModel under test. */
    var clock: () -> Long = { 0L }

    override val state: StateFlow<PlayerState> = stateFlow
    override val queue: StateFlow<List<QueueEntry>> = queueFlow
    override val audioSessionId: StateFlow<Int?> = audioSessionIdFlow
    override val sleepTimer: StateFlow<SleepTimerState> = sleepTimerFlow

    override fun positionMs(): Flow<Long> = flowOf(0L)
    override fun playSongs(songs: List<Song>, startIndex: Int) { lastPlay = PlayCall(songs, startIndex) }
    override fun shuffleSongs(songs: List<Song>) { lastShuffle = songs }
    override fun addToQueue(songs: List<Song>) { lastAddToQueue = songs }
    override fun togglePlayPause() { playPauseToggles++ }
    override fun next() { nexts++ }
    override fun previous() { previouses++ }
    override fun seekTo(positionMs: Long) { lastSeek = positionMs }
    override fun setShuffle(enabled: Boolean) {
        shuffleCalls += enabled
        stateFlow.value = stateFlow.value.copy(playMode = stateFlow.value.playMode.copy(shuffle = enabled))
    }
    override fun setRepeat(mode: RepeatMode) {
        repeatCalls += mode
        stateFlow.value = stateFlow.value.copy(playMode = stateFlow.value.playMode.copy(repeat = mode))
    }
    override fun playQueueIndex(index: Int) { played += index }
    override fun moveQueueItem(from: Int, to: Int) { moves += from to to }
    override fun moveInPlayOrder(fromIndex: Int, toIndex: Int) { playOrderMoves += fromIndex to toIndex }
    override fun removeQueueItem(index: Int) { removed += index }
    override fun clearUserQueue(): Boolean {
        userQueueClears++
        return clearUserQueueResult
    }
    override fun startSleepTimer(durationMs: Long) {
        sleepTimerStarts += durationMs
        sleepTimerFlow.value = SleepTimerState.Until(clock() + durationMs)
    }
    override fun startSleepTimerEndOfTrack() {
        sleepTimerEndOfTrackStarts++
        sleepTimerFlow.value = SleepTimerState.EndOfTrack
    }
    /** Holds only the current song of a connected player, like the real connection. */
    override suspend fun holdForEdit(songId: Long): EditHold? {
        holdRequests += songId
        val state = stateFlow.value
        if (!state.isConnected || state.current?.songId != songId) return null
        // Like the real connection: a prepared current song is stopped, playing or paused.
        return EditHold(songId, state.currentIndex, positionMsValue, state.isPlaying)
    }

    override suspend fun refreshSongs(songs: List<Song>, hold: EditHold?) {
        refreshes += RefreshCall(songs, hold)
    }

    override fun cancelSleepTimer() {
        sleepTimerCancels++
        sleepTimerFlow.value = SleepTimerState.Off
    }
}
