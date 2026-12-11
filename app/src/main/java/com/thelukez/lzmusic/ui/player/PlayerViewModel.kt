package com.thelukez.lzmusic.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.artwork.ArtworkColorSource
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import com.thelukez.lzmusic.domain.model.QueueItem
import com.thelukez.lzmusic.domain.playback.PlayMode
import com.thelukez.lzmusic.domain.playback.next
import com.thelukez.lzmusic.playback.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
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
) {
    val isVisible: Boolean get() = current != null
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val conn: PlayerConnection,
    private val favorites: FavoritesRepository,
    colors: ArtworkColorSource,
) : ViewModel() {

    private val current = conn.state.map { it.current }.distinctUntilChanged()

    private val isFavorite = current
        .map { it?.songId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(false) else favorites.isFavorite(id) }

    // Keeps the previous color until the next album's color is ready, so the change animates.
    private val background = current
        .map { it?.albumId }
        .distinctUntilChanged()
        .mapLatest { albumId -> playerBackgroundArgb(albumId?.let { colors.swatchArgb(it) }) }
        .onStart { emit(DEFAULT_PLAYER_BACKGROUND_ARGB) }

    val uiState: StateFlow<PlayerUiState> =
        combine(conn.state, isFavorite, background) { state, favorite, backgroundArgb ->
            PlayerUiState(
                current = state.current,
                isPlaying = state.isPlaying,
                durationMs = state.durationMs,
                playMode = state.playMode,
                isFavorite = favorite,
                backgroundArgb = backgroundArgb,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerUiState())

    val positionMs: StateFlow<Long> = conn.positionMs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /** The service's audio session id for the phone's equalizer panel; null while not connected. */
    val audioSessionId: StateFlow<Int?> = conn.audioSessionId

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

    fun toggleFavorite() {
        val songId = conn.state.value.current?.songId ?: return
        viewModelScope.launch { favorites.toggle(songId) }
    }
}
