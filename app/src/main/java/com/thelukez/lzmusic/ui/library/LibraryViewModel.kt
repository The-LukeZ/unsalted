package com.thelukez.lzmusic.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.Song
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
) {
    val showEmpty: Boolean get() = isLoaded && !isSyncing && songs.isEmpty()
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    repo: LibraryRepository,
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
        combine(lists, repo.isSyncing) { state, syncing -> state.copy(isSyncing = syncing) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())
}
