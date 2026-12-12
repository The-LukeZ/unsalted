package com.thelukez.lzmusic.ui.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import com.thelukez.lzmusic.data.repository.PlaylistRepository
import com.thelukez.lzmusic.domain.PlaylistNameError
import com.thelukez.lzmusic.domain.model.PlaylistKey
import com.thelukez.lzmusic.domain.model.PlaylistSummary
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.model.canRemove
import com.thelukez.lzmusic.domain.model.canReorder
import com.thelukez.lzmusic.domain.model.indexOfSong
import com.thelukez.lzmusic.playback.PlayerConnection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * [summary] is null until the playlist has loaded; a user playlist that no longer exists stays null and
 * [PlaylistDetailViewModel.closed] fires. [existingNames] are the user playlists' names (id to name), for the
 * rename dialog.
 */
data class PlaylistDetailUiState(
    val summary: PlaylistSummary? = null,
    val songs: List<Song> = emptyList(),
    val totalDurationMs: Long = 0,
    val canRemove: Boolean = false,
    val canReorder: Boolean = false,
    val isUser: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
    val existingNames: Map<Long, String> = emptyMap(),
)

@HiltViewModel(assistedFactory = PlaylistDetailViewModel.Factory::class)
class PlaylistDetailViewModel @AssistedInject constructor(
    @Assisted private val key: PlaylistKey,
    private val repo: PlaylistRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
) : ViewModel() {

    private val userKey = key as? PlaylistKey.User

    private val initial = PlaylistDetailUiState(
        canRemove = key.canRemove,
        canReorder = key.canReorder,
        isUser = userKey != null,
    )

    val uiState: StateFlow<PlaylistDetailUiState> = combine(
        repo.summary(key),
        repo.songs(key),
        favorites.favoriteIds,
        repo.userPlaylists.map { list -> list.mapNotNull { p -> (p.key as? PlaylistKey.User)?.let { it.id to p.name.orEmpty() } }.toMap() },
    ) { summary, songs, favoriteIds, names ->
        initial.copy(
            summary = summary,
            songs = songs,
            totalDurationMs = songs.sumOf { it.durationMs },
            favoriteIds = favoriteIds,
            existingNames = if (userKey != null) names else emptyMap(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    private val closedEvents = Channel<Unit>(Channel.CONFLATED)
    private var isClosed = false

    /** Fires once when the screen should close: after [delete], or when a user playlist is gone. */
    val closed: Flow<Unit> = closedEvents.receiveAsFlow()

    init {
        if (userKey != null) {
            viewModelScope.launch {
                repo.summary(key).first { it == null }
                signalClosed()
            }
        }
    }

    private fun signalClosed() {
        if (isClosed) return
        isClosed = true
        closedEvents.trySend(Unit)
    }

    /** Queues the whole playlist and starts at [song]; does nothing when the song left the playlist meanwhile. */
    fun playSong(song: Song) {
        val songs = uiState.value.songs
        val index = songs.indexOfSong(song)
        if (index >= 0) player.playSongs(songs, index)
    }

    fun play() = player.playSongs(uiState.value.songs, 0)

    fun shuffle() = player.shuffleSongs(uiState.value.songs)

    /** Plays [songs] from the first one, in the order given. */
    fun playSongs(songs: List<Song>) {
        if (songs.isNotEmpty()) player.playSongs(songs, 0)
    }

    fun addToQueue(songs: List<Song>) {
        if (songs.isNotEmpty()) player.addToQueue(songs)
    }

    /** Removes the songs from a user playlist; on Favorites it removes the hearts. Does nothing on automatic playlists. */
    fun remove(songIds: List<Long>) {
        if (!key.canRemove || songIds.isEmpty()) return
        viewModelScope.launch { repo.remove(key, songIds) }
    }

    /** Moves the song at visible index [from] to [to]. Only user playlists have an order. */
    fun move(from: Int, to: Int) {
        val user = userKey ?: return
        viewModelScope.launch { repo.move(user, from, to) }
    }

    /** Returns null when renamed, the reason otherwise. Does nothing on built-in playlists. */
    suspend fun rename(name: String): PlaylistNameError? = userKey?.let { repo.rename(it.id, name) }

    fun delete() {
        val user = userKey ?: return
        viewModelScope.launch {
            repo.delete(user.id)
            signalClosed()
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(key: PlaylistKey): PlaylistDetailViewModel
    }
}
