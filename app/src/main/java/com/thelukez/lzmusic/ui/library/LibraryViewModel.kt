package com.thelukez.lzmusic.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.playback.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class LibraryUiState(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val rootFolders: List<Folder> = emptyList(),
    val isLoaded: Boolean = false,
    val isSyncing: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
) {
    val showEmpty: Boolean get() = isLoaded && !isSyncing && songs.isEmpty()

    /** Songs stored directly in the storage root, shown at the end of the Folders tab. */
    val rootSongs: List<Song> = songs.filter { it.relativePath == "" }
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    repo: LibraryRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
) : ViewModel() {

    init {
        repo.requestSync()
    }

    private val lists = combine(
        repo.songs,
        repo.albums,
        repo.artists,
        repo.folderChildren(""),
    ) { songs, albums, artists, rootFolders ->
        LibraryUiState(
            songs = songs,
            albums = albums,
            artists = artists,
            rootFolders = rootFolders,
            isLoaded = true,
        )
    }

    val uiState: StateFlow<LibraryUiState> =
        combine(lists, repo.isSyncing, favorites.favoriteIds) { state, syncing, favoriteIds ->
            state.copy(isSyncing = syncing, favoriteIds = favoriteIds)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    /** Queues the whole Songs list and starts at [index]. */
    fun playSong(index: Int) = player.playSongs(uiState.value.songs, index)

    /** Queues the songs in the storage root and starts at [index]. */
    fun playRootFolderSong(index: Int) = player.playSongs(uiState.value.rootSongs, index)


    fun addToQueue(song: Song) = player.addToQueue(listOf(song))
}
