package com.thelukez.lzmusic.ui.search

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.ui.components.ArtistRow
import com.thelukez.lzmusic.ui.components.ArtworkImage
import com.thelukez.lzmusic.ui.components.RowSelection
import com.thelukez.lzmusic.ui.components.SelectionActionBar
import com.thelukez.lzmusic.ui.components.SelectionTopBar
import com.thelukez.lzmusic.ui.components.SongRow
import com.thelukez.lzmusic.ui.components.albumArtistLabel
import com.thelukez.lzmusic.ui.components.albumLabel
import com.thelukez.lzmusic.ui.components.rememberSongSelection
import com.thelukez.lzmusic.ui.components.selectedInListOrder
import com.thelukez.lzmusic.ui.playlist.rememberAddToPlaylist

/** Artists and albums show this many rows until "Show all" is tapped. */
private const val COLLAPSED_ROWS = 5

/**
 * Search over songs, albums and artists while typing. The field is focused when the screen opens with no
 * query yet. Song rows behave as in the Songs tab: options sheet, swipe to queue and multi-select.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val results = state.results
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    // Kept here, not read from the state, so the cursor does not wait for the ViewModel.
    var text by rememberSaveable { mutableStateOf(state.query) }
    var showAllArtists by rememberSaveable { mutableStateOf(false) }
    var showAllAlbums by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSongSelection(results.songs)
    val addToPlaylist = rememberAddToPlaylist(onAdded = selection::clear)
    BackHandler(selection.isActive) { selection.clear() }

    LaunchedEffect(Unit) {
        // Coming back from an album or artist keeps the query and leaves the keyboard down.
        if (text.isEmpty()) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(selection.isActive) {
        if (selection.isActive) focusManager.clearFocus()
    }

    Scaffold(
        topBar = {
            if (selection.isActive) {
                SelectionTopBar(
                    count = selection.ids.size,
                    onSelectAll = { selection.selectAll(results.songs) },
                    onClose = selection::clear,
                )
            } else {
                TopAppBar(
                    title = {
                        TextField(
                            value = text,
                            onValueChange = {
                                text = it
                                viewModel.onQueryChange(it)
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                            placeholder = { Text(stringResource(R.string.search_field_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        if (text.isNotEmpty()) {
                            IconButton(onClick = {
                                text = ""
                                viewModel.onQueryChange("")
                                focusRequester.requestFocus()
                            }) {
                                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.search_clear))
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (selection.isActive) {
                SelectionActionBar(
                    onPlay = {
                        viewModel.playSongs(selectedInListOrder(results.songs, selection.ids))
                        selection.clear()
                    },
                    onAddToQueue = {
                        viewModel.addToQueue(selectedInListOrder(results.songs, selection.ids))
                        Toast.makeText(context, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
                        selection.clear()
                    },
                    onAddToPlaylist = { addToPlaylist(selectedInListOrder(results.songs, selection.ids).map { it.id }) },
                    onRemove = null,
                )
            }
        },
    ) { innerPadding ->
        val noMatches = results.artists.isEmpty() && results.albums.isEmpty() && results.songs.isEmpty()
        when {
            state.isBlank -> Message(stringResource(R.string.search_prompt), Modifier.padding(innerPadding))
            noMatches && !state.isSearching ->
                Message(stringResource(R.string.search_no_results, state.query.trim()), Modifier.padding(innerPadding))
            else -> LazyColumn(Modifier.fillMaxSize().padding(innerPadding)) {
                if (results.artists.isNotEmpty()) {
                    item(key = "artists-header", contentType = "header") { SectionTitle(stringResource(R.string.tab_artists)) }
                    items(
                        if (showAllArtists) results.artists else results.artists.take(COLLAPSED_ROWS),
                        key = { "artist:${it.key}" },
                        contentType = { "artist" },
                    ) { artist ->
                        ArtistRow(artist = artist, onClick = { onOpenArtist(artist.key) })
                    }
                    if (!showAllArtists && results.artists.size > COLLAPSED_ROWS) {
                        item(key = "artists-all", contentType = "more") { ShowAll { showAllArtists = true } }
                    }
                }
                if (results.albums.isNotEmpty()) {
                    item(key = "albums-header", contentType = "header") { SectionTitle(stringResource(R.string.tab_albums)) }
                    items(
                        if (showAllAlbums) results.albums else results.albums.take(COLLAPSED_ROWS),
                        key = { "album:${it.id}" },
                        contentType = { "album" },
                    ) { album ->
                        AlbumResultRow(album = album, onClick = { onOpenAlbum(album.id) })
                    }
                    if (!showAllAlbums && results.albums.size > COLLAPSED_ROWS) {
                        item(key = "albums-all", contentType = "more") { ShowAll { showAllAlbums = true } }
                    }
                }
                if (results.songs.isNotEmpty()) {
                    item(key = "songs-header", contentType = "header") { SectionTitle(stringResource(R.string.tab_songs)) }
                    items(results.songs, key = { "song:${it.id}" }, contentType = { "song" }) { song ->
                        SongRow(
                            song = song,
                            onClick = { viewModel.playSong(song) },
                            onAddToQueue = { viewModel.addToQueue(listOf(song)) },
                            isFavorite = song.id in state.favoriteIds,
                            onOpenAlbum = onOpenAlbum,
                            onOpenArtist = onOpenArtist,
                            selection = if (selection.isActive) {
                                RowSelection(selected = song.id in selection.ids, onToggle = { selection.toggle(song.id) })
                            } else {
                                null
                            },
                            onSelect = { selection.start(song.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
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

@Composable
private fun ShowAll(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(stringResource(R.string.search_show_all))
    }
}

@Composable
private fun AlbumResultRow(album: Album, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        ArtworkImage(
            albumId = album.id,
            contentDescription = null,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = albumLabel(album.title),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.separated_pair,
                    albumArtistLabel(album),
                    pluralStringResource(R.plurals.song_count, album.songCount, album.songCount),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
