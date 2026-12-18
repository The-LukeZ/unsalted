package com.thelukez.unsalted.ui.player

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.artwork.ArtworkColorSource
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.toggleOrLog
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.domain.playback.next
import com.thelukez.unsalted.playback.PlayerConnection
import com.thelukez.unsalted.playback.userQueueIndicesToClear
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlayerUiState(
    val current: QueueItem? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0,
    val playMode: PlayMode = PlayMode(),
    val isFavorite: Boolean = false,
    val backgroundArgb: Int = DEFAULT_PLAYER_BACKGROUND_ARGB,
    val sleepTimer: SleepTimerState = SleepTimerState.Off,
    /** At least one user-queued song other than the current one; shows "Clear queued songs". */
    val hasQueuedSongs: Boolean = false,
) {
    val isVisible: Boolean get() = current != null
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel internal constructor(
    private val conn: PlayerConnection,
    private val favorites: FavoritesRepository,
    colors: ArtworkColorSource,
    /** `SystemClock.elapsedRealtime`; replaced in tests. */
    private val elapsedRealtimeMs: () -> Long,
) : ViewModel() {

    @Inject constructor(
        conn: PlayerConnection,
        favorites: FavoritesRepository,
        colors: ArtworkColorSource,
    ) : this(conn, favorites, colors, SystemClock::elapsedRealtime)

    private val current = conn.state.map { it.current }.distinctUntilChanged()

    private val isFavorite = current
        .map { it?.songId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(false) else favorites.isFavorite(id) }

    // Keeps the previous color until the next song's color is ready, so the change animates. The color source
    // emits again after a cover edit of the current song.
    private val background = current
        .map { it?.songId }
        .distinctUntilChanged()
        .flatMapLatest { songId -> if (songId == null) flowOf(null) else colors.swatchArgb(songId) }
        .map(::playerBackgroundArgb)
        .onStart { emit(DEFAULT_PLAYER_BACKGROUND_ARGB) }

    val uiState: StateFlow<PlayerUiState> =
        combine(conn.state, isFavorite, background, conn.sleepTimer, conn.queue) {
                state, favorite, backgroundArgb, sleepTimer, queue ->
            PlayerUiState(
                current = state.current,
                isPlaying = state.isPlaying,
                durationMs = state.durationMs,
                playMode = state.playMode,
                isFavorite = favorite,
                backgroundArgb = backgroundArgb,
                sleepTimer = sleepTimer,
                hasQueuedSongs = userQueueIndicesToClear(queue, state.currentIndex).isNotEmpty(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerUiState())

    val positionMs: StateFlow<Long> = conn.positionMs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /** The service's audio session id for the phone's equalizer panel; null while not connected. */
    val audioSessionId: StateFlow<Int?> = conn.audioSessionId

    /** Time left on a timed sleep timer, ticking once a second; null when off or at the end of the track. */
    val sleepRemainingMs: StateFlow<Long?> = conn.sleepTimer
        .flatMapLatest { timer ->
            if (timer is SleepTimerState.Until) {
                flow<Long?> {
                    while (true) {
                        emit((timer.endAtElapsedMs - elapsedRealtimeMs()).coerceAtLeast(0))
                        delay(SLEEP_TICK_MS)
                    }
                }
            } else {
                flowOf<Long?>(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun togglePlayPause() = conn.togglePlayPause()
    fun next() = conn.next()
    fun previous() = conn.previous()
    fun seekTo(ms: Long) {
        val duration = conn.state.value.durationMs
        conn.seekTo(if (duration > 0) ms.coerceIn(0, duration) else ms.coerceAtLeast(0))
    }

    fun toggleShuffle() {
        conn.setShuffle(!conn.state.value.playMode.shuffle)
    }

    fun cycleRepeat() {
        conn.setRepeat(conn.state.value.playMode.repeat.next())
    }

    /** False when the player is not connected: nothing was cleared, so the screen shows no confirmation. */
    fun clearUserQueue(): Boolean = conn.clearUserQueue()

    fun startSleepTimer(minutes: Int) = conn.startSleepTimer(minutes * 60_000L)
    fun startSleepTimerEndOfTrack() = conn.startSleepTimerEndOfTrack()
    fun cancelSleepTimer() = conn.cancelSleepTimer()

    fun toggleFavorite() {
        val songId = conn.state.value.current?.songId ?: return
        viewModelScope.launch { favorites.toggleOrLog(songId) }
    }
}

private const val SLEEP_TICK_MS = 1_000L
