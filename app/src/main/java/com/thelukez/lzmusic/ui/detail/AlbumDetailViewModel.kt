package com.thelukez.lzmusic.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.text.normalizeKey
import com.thelukez.lzmusic.playback.PlayerConnection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    repo: LibraryRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
) : ViewModel() {

    val uiState: StateFlow<AlbumDetailUiState> =
        combine(repo.album(albumId), repo.albumSongs(albumId), favorites.favoriteIds) { album, songs, favoriteIds ->
            AlbumDetailUiState(album = album, songs = songs, isLoaded = true, favoriteIds = favoriteIds)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumDetailUiState())

    fun play(index: Int = 0) = player.playSongs(uiState.value.songs, index)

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
