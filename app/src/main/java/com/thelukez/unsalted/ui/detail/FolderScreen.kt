package com.thelukez.unsalted.ui.detail

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.unsalted.ui.components.FolderRow
import com.thelukez.unsalted.ui.components.SongRow
import com.thelukez.unsalted.ui.components.rememberEditTagsOfSongs
import com.thelukez.unsalted.ui.components.rememberSelectionChrome

/** Subfolders of [path] first, then the songs stored directly in it. */
@Composable
fun FolderScreen(
    path: String,
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: FolderViewModel = hiltViewModel<FolderViewModel, FolderViewModel.Factory> { it.create(path) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val chrome = rememberSelectionChrome(
        songs = state.songs,
        onPlay = viewModel::playSongs,
        onAddToQueue = viewModel::addToQueue,
        onEditTags = rememberEditTagsOfSongs(),
    )
    val selection = chrome.selection

    Scaffold(
        topBar = { chrome.TopBar { DetailTopBar(title = state.name, onBack = onBack) } },
        bottomBar = { chrome.BottomBar() },
    ) { innerPadding ->
        LazyColumn(Modifier.fillMaxSize().padding(innerPadding)) {
            item(key = "play-shuffle", contentType = "play-shuffle") {
                PlayShuffleButtons(onPlay = viewModel::play, onShuffle = viewModel::shuffle)
            }
            items(state.subfolders, key = { it.path }, contentType = { "folder" }) { folder ->
                FolderRow(folder = folder, onClick = { onOpenFolder(folder.path) })
            }
            items(state.songs, key = { it.id }, contentType = { "song" }) { song ->
                SongRow(
                    song = song,
                    onClick = { viewModel.playSongInFolder(song) },
                    onAddToQueue = { viewModel.addToQueue(song) },
                    isFavorite = song.id in state.favoriteIds,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    selection = selection.rowSelection(song.id),
                    onSelect = { selection.start(song.id) },
                )
            }
        }
    }
}
