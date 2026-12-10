package com.thelukez.lzmusic.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.domain.model.Song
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
)

/** [artistKey] is the normalized artist name; `""` is "Unknown artist". */
@HiltViewModel(assistedFactory = ArtistDetailViewModel.Factory::class)
class ArtistDetailViewModel @AssistedInject constructor(
    @Assisted artistKey: String,
    repo: LibraryRepository,
) : ViewModel() {

    val uiState: StateFlow<ArtistDetailUiState> =
        combine(
            repo.artist(artistKey),
            repo.artistAlbums(artistKey),
            repo.artistSongs(artistKey),
        ) { artist, albums, songs ->
            ArtistDetailUiState(artist = artist, albums = albums, songs = songs, isLoaded = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArtistDetailUiState())

    @AssistedFactory
    interface Factory {
        fun create(artistKey: String): ArtistDetailViewModel
    }
}
