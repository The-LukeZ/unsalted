package com.thelukez.unsalted.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.model.indexOfSong
import com.thelukez.unsalted.playback.PlayerConnection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ArtistDetailUiState(
    val artist: Artist? = null,
    val albums: List<Album> = emptyList(),
    val songs: List<Song> = emptyList(),
    val isLoaded: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
)

/** [artistKey] is the normalized artist name; `""` is "Unknown artist". */
@HiltViewModel(assistedFactory = ArtistDetailViewModel.Factory::class)
class ArtistDetailViewModel @AssistedInject constructor(
    @Assisted artistKey: String,
    repo: LibraryRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
) : ViewModel() {

    val uiState: StateFlow<ArtistDetailUiState> =
        combine(
            repo.artist(artistKey),
            repo.artistAlbums(artistKey),
            repo.artistSongs(artistKey),
            favorites.favoriteIds,
        ) { artist, albums, songs, favoriteIds ->
            ArtistDetailUiState(
                artist = artist,
                albums = albums,
                songs = songs,
                isLoaded = true,
                favoriteIds = favoriteIds,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArtistDetailUiState())

    fun play() = player.playSongs(uiState.value.songs, 0)

    /** Starts at [song]; does nothing when it left the artist's list meanwhile. */
    fun playSong(song: Song) {
        val songs = uiState.value.songs
        val index = songs.indexOfSong(song)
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
        fun create(artistKey: String): ArtistDetailViewModel
    }
}
