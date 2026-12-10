package com.thelukez.lzmusic.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.domain.FolderTree
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.Song
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class FolderUiState(
    val name: String,
    val subfolders: List<Folder> = emptyList(),
    val songs: List<Song> = emptyList(),
)

/** [path] is a MediaStore relative path ending in `/`. */
@HiltViewModel(assistedFactory = FolderViewModel.Factory::class)
class FolderViewModel @AssistedInject constructor(
    @Assisted path: String,
    repo: LibraryRepository,
) : ViewModel() {

    private val name = FolderTree.nameOf(path)

    val uiState: StateFlow<FolderUiState> =
        combine(repo.folderChildren(path), repo.folderSongs(path)) { subfolders, songs ->
            FolderUiState(name = name, subfolders = subfolders, songs = songs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FolderUiState(name = name))

    @AssistedFactory
    interface Factory {
        fun create(path: String): FolderViewModel
    }
}
