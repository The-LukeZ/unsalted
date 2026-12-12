package com.thelukez.lzmusic.ui.detail

import androidx.activity.compose.BackHandler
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
import com.thelukez.lzmusic.ui.components.FolderRow
import com.thelukez.lzmusic.ui.components.SelectionTopBar
import com.thelukez.lzmusic.ui.components.SongRow
import com.thelukez.lzmusic.ui.components.rememberSongSelection
import com.thelukez.lzmusic.ui.playlist.rememberAddToPlaylist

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

    val selection = rememberSongSelection(state.songs)
    val addToPlaylist = rememberAddToPlaylist(onAdded = selection::clear)
    BackHandler(selection.isActive) { selection.clear() }

    Scaffold(
        topBar = {
            if (selection.isActive) {
                SelectionTopBar(
                    count = selection.ids.size,
                    onSelectAll = { selection.selectAll(state.songs) },
                    onClose = selection::clear,
                )
            } else {
                DetailTopBar(title = state.name, onBack = onBack)
            }
        },
        bottomBar = {
            DetailSelectionBar(
                selection = selection,
                songs = state.songs,
                onPlay = viewModel::playSongs,
                onAddToQueue = viewModel::addToQueue,
                onAddToPlaylist = addToPlaylist,
            )
        },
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
