package com.thelukez.unsalted.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.domain.FolderTree
import com.thelukez.unsalted.domain.model.Folder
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
import kotlinx.coroutines.launch

data class FolderUiState(
    val name: String,
    val subfolders: List<Folder> = emptyList(),
    val songs: List<Song> = emptyList(),
    val favoriteIds: Set<Long> = emptySet(),
)

/** [path] is a MediaStore relative path ending in `/`. */
@HiltViewModel(assistedFactory = FolderViewModel.Factory::class)
class FolderViewModel @AssistedInject constructor(
    @Assisted private val path: String,
    private val repo: LibraryRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
) : ViewModel() {

    private val name = FolderTree.nameOf(path)

    val uiState: StateFlow<FolderUiState> =
        combine(repo.folderChildren(path), repo.folderSongs(path), favorites.favoriteIds) { subfolders, songs, favoriteIds ->
            FolderUiState(name = name, subfolders = subfolders, songs = songs, favoriteIds = favoriteIds)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FolderUiState(name = name))

    /** Plays every song in this folder and its subfolders. */
    fun play() {
        viewModelScope.launch { player.playSongs(repo.songsUnderFolder(path), 0) }
    }

    fun shuffle() {
        viewModelScope.launch { player.shuffleSongs(repo.songsUnderFolder(path)) }
    }

    /** Queues the songs stored directly in this folder and starts at [song]; does nothing if it left the folder. */
    fun playSongInFolder(song: Song) {
        val songs = uiState.value.songs
        val index = songs.indexOfSong(song)
        if (index >= 0) player.playSongs(songs, index)
    }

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
        fun create(path: String): FolderViewModel
    }
}
