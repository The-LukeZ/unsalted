package com.thelukez.unsalted.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.text.normalizeKey
import com.thelukez.unsalted.playback.PlayerConnection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

data class AlbumDetailUiState(
    val album: Album? = null,
    val songs: List<Song> = emptyList(),
    val isLoaded: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
) {
    /** Distinct tagged disc numbers; songs without a disc number do not count. */
    val discCount: Int get() = songs.mapNotNull { it.discNumber }.distinct().size

    /**
     * Artist page to link from the album header, or null. Artists are grouped by track artist,
     * so the album artist links only when one of the album's songs has that artist.
     */
    val artistKey: String?
        get() {
            val name = album?.takeUnless { it.isVariousArtists }?.artist ?: return null
            val key = normalizeKey(name)
            return key.takeIf { key.isNotEmpty() && songs.any { it.artistKey == key } }
        }
}

@HiltViewModel(assistedFactory = AlbumDetailViewModel.Factory::class)
class AlbumDetailViewModel @AssistedInject constructor(
    @Assisted albumId: Long,
    private val repo: LibraryRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
) : ViewModel() {

    /** The album shown: the one opened, or the one its songs moved to (see [followSongs]). */
    private val shownAlbumId = MutableStateFlow(albumId)

    /** The songs the album showed last, so the screen can follow them when the album ID goes away. */
    private var lastSongIds: List<Long> = emptyList()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<AlbumDetailUiState> = shownAlbumId
        .flatMapLatest { id ->
            combine(repo.album(id), repo.albumSongs(id), favorites.favoriteIds) { album, songs, favoriteIds ->
                AlbumDetailUiState(album = album, songs = songs, isLoaded = true, favoriteIds = favoriteIds)
            }
        }
        .filter { state -> !(state.album == null && followSongs()) }
        .onEach { state -> if (state.songs.isNotEmpty()) lastSongIds = state.songs.map { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumDetailUiState())

    /**
     * A tag edit (album or album artist) can make MediaStore file the album's songs under a new album ID, and the
     * sync then empties this one. When the songs shown last are still in the library under another album, show
     * that album instead (the one most of them are in). Returns true when it switched.
     */
    private suspend fun followSongs(): Boolean {
        if (lastSongIds.isEmpty()) return false
        val movedTo = repo.songsByIds(lastSongIds)
            .map { it.albumId }
            .filter { it != shownAlbumId.value }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: return false
        shownAlbumId.value = movedTo
        return true
    }

    fun play(index: Int = 0) = player.playSongs(uiState.value.songs, index)

    /** Plays the album from the song with [songId]; does nothing when it left the album meanwhile. */
    fun playFrom(songId: Long) {
        val songs = uiState.value.songs
        val index = songs.indexOfFirst { it.id == songId }
        if (index >= 0) player.playSongs(songs, index)
    }

    fun shuffle() = player.shuffleSongs(uiState.value.songs)

    /** Plays [songs] from the first one, in the order given. */
    fun playSongs(songs: List<Song>) {
        if (songs.isNotEmpty()) player.playSongs(songs, 0)
    }

    fun addToQueue(song: Song) = player.addToQueue(listOf(song))

    /** Queues [songs] in the order given. */
    fun addToQueue(songs: List<Song>) {
        if (songs.isNotEmpty()) player.addToQueue(songs)
    }

    @AssistedFactory
    interface Factory {
        fun create(albumId: Long): AlbumDetailViewModel
    }
}
