package com.thelukez.lzmusic.ui.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.ui.components.AlbumCard
import com.thelukez.lzmusic.ui.components.SelectionTopBar
import com.thelukez.lzmusic.ui.components.SongRow
import com.thelukez.lzmusic.ui.components.artistLabel
import com.thelukez.lzmusic.ui.components.rememberSongSelection
import com.thelukez.lzmusic.ui.playlist.rememberAddToPlaylist

@Composable
fun ArtistDetailScreen(
    artistKey: String,
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    viewModel: ArtistDetailViewModel = hiltViewModel<ArtistDetailViewModel, ArtistDetailViewModel.Factory> {
        it.create(artistKey)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val artist = state.artist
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
                DetailTopBar(title = "", onBack = onBack)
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
        when {
            artist != null -> LazyColumn(Modifier.fillMaxSize().padding(innerPadding)) {
                item(key = "header", contentType = "header") { ArtistHeader(artist) }
                item(key = "play-shuffle", contentType = "play-shuffle") {
                    PlayShuffleButtons(onPlay = { viewModel.play() }, onShuffle = viewModel::shuffle)
                }
                if (state.albums.isNotEmpty()) {
                    item(key = "albums-title", contentType = "section") {
                        SectionTitle(stringResource(R.string.tab_albums))
                    }
                    item(key = "albums", contentType = "albums") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(state.albums, key = { it.id }) { album ->
                                AlbumCard(
                                    album = album,
                                    onClick = { onOpenAlbum(album.id) },
                                    modifier = Modifier.width(140.dp),
                                )
                            }
                        }
                    }
                }
                item(key = "songs-title", contentType = "section") {
                    SectionTitle(stringResource(R.string.tab_songs))
                }
                items(state.songs, key = { it.id }, contentType = { "song" }) { song ->
                    SongRow(
                        song = song,
                        onClick = { viewModel.playSong(song) },
                        onAddToQueue = { viewModel.addToQueue(song) },
                        isFavorite = song.id in state.favoriteIds,
                        onOpenAlbum = onOpenAlbum,
                        selection = selection.rowSelection(song.id),
                        onSelect = { selection.start(song.id) },
                    )
                }
            }
            state.isLoaded -> MissingMessage(
                text = stringResource(R.string.artist_missing),
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun ArtistHeader(artist: Artist) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(text = artistLabel(artist.name), style = MaterialTheme.typography.headlineMedium)
        Text(
            text = stringResource(
                R.string.separated_pair,
                pluralStringResource(R.plurals.album_count, artist.albumCount, artist.albumCount),
                pluralStringResource(R.plurals.song_count, artist.songCount, artist.songCount),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}
