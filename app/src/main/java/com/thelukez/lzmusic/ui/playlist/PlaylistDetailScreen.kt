package com.thelukez.lzmusic.ui.playlist

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.model.PlaylistKey
import com.thelukez.lzmusic.domain.model.PlaylistSummary
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.sort.SongSortField
import com.thelukez.lzmusic.ui.components.RowSelection
import com.thelukez.lzmusic.ui.components.SelectionActionBar
import com.thelukez.lzmusic.ui.components.SelectionTopBar
import com.thelukez.lzmusic.ui.components.SongRow
import com.thelukez.lzmusic.ui.components.SongSelection
import com.thelukez.lzmusic.ui.components.formatDuration
import com.thelukez.lzmusic.ui.components.playlistLabel
import com.thelukez.lzmusic.ui.components.rememberSongSelection
import com.thelukez.lzmusic.ui.components.selectedInListOrder
import com.thelukez.lzmusic.ui.detail.DetailTopBar
import com.thelukez.lzmusic.ui.detail.PlayShuffleButtons
import com.thelukez.lzmusic.ui.library.SortMenu
import com.thelukez.lzmusic.ui.library.label
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Items in front of the songs in the list: the header. */
internal const val HEADER_ITEMS = 1

/**
 * One playlist: header with Play and Shuffle, then its songs. User playlists can be renamed, deleted and
 * reordered by dragging; Favorites and user playlists can remove songs; the automatic playlists are read-only.
 * All songs is read-only too, but has the song sort menu and the A-Z fast scroller.
 */
@Composable
fun PlaylistDetailScreen(
    key: PlaylistKey,
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel<PlaylistDetailViewModel, PlaylistDetailViewModel.Factory> {
        it.create(key)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = state.summary
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selection = rememberSongSelection(state.songs)
    val addToPlaylist = rememberAddToPlaylist(onAdded = selection::clear)
    var showRename by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    BackHandler(selection.isActive) { selection.clear() }

    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(viewModel) { viewModel.closed.collect { currentOnBack() } }

    Scaffold(
        topBar = {
            if (selection.isActive) {
                SelectionTopBar(
                    count = selection.ids.size,
                    onSelectAll = { selection.selectAll(state.songs) },
                    onClose = selection::clear,
                )
            } else {
                DetailTopBar(
                    title = "",
                    onBack = onBack,
                    actions = {
                        state.sort?.let { sort ->
                            SortMenu(
                                order = sort,
                                fields = SongSortField.entries,
                                labelOf = { it.label() },
                                onChange = viewModel::setSort,
                            )
                        }
                        if (state.isUser && summary != null) {
                            PlaylistMenu(onRename = { showRename = true }, onDelete = { showDelete = true })
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (selection.isActive) {
                SelectionActionBar(
                    onPlay = {
                        viewModel.playSongs(selectedInListOrder(state.songs, selection.ids))
                        selection.clear()
                    },
                    onAddToQueue = {
                        viewModel.addToQueue(selectedInListOrder(state.songs, selection.ids))
                        Toast.makeText(context, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
                        selection.clear()
                    },
                    onAddToPlaylist = { addToPlaylist(selectedInListOrder(state.songs, selection.ids).map { it.id }) },
                    onRemove = if (state.canRemove) {
                        {
                            viewModel.remove(selectedInListOrder(state.songs, selection.ids).map { it.id })
                            selection.clear()
                        }
                    } else {
                        null
                    },
                )
            }
        },
    ) { innerPadding ->
        val sort = state.sort
        if (summary != null && sort != null) {
            AllSongsList(
                songs = state.songs,
                sort = sort,
                onPlay = viewModel::playSong,
                onAddToQueue = { viewModel.addToQueue(listOf(it)) },
                favoriteIds = state.favoriteIds,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                selection = selection,
                header = {
                    PlaylistHeader(summary, state.songs.size, state.totalDurationMs, onPlay = viewModel::play, onShuffle = viewModel::shuffle)
                },
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            )
        } else if (summary != null) {
            PlaylistSongs(
                summary = summary,
                songs = state.songs,
                totalDurationMs = state.totalDurationMs,
                favoriteIds = state.favoriteIds,
                canRemove = state.canRemove,
                canReorder = state.canReorder,
                selection = selection,
                onPlay = viewModel::playSong,
                onPlayAll = viewModel::play,
                onShuffle = viewModel::shuffle,
                onAddToQueue = { viewModel.addToQueue(listOf(it)) },
                onRemove = { viewModel.remove(listOf(it.id)) },
                onMove = viewModel::move,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }

    if (showRename && summary != null) {
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_rename_title),
            initial = summary.name.orEmpty(),
            existingNames = state.existingNames,
            exceptId = (summary.key as? PlaylistKey.User)?.id,
            onConfirm = { name ->
                showRename = false
                scope.launch {
                    // The dialog checks the name, so this only happens when another playlist took it meanwhile.
                    viewModel.rename(name)?.let { error ->
                        Toast.makeText(context, playlistNameErrorText(context.resources, error), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showRename = false },
        )
    }
    if (showDelete && summary != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            text = { Text(stringResource(R.string.playlist_delete_confirm, summary.name.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.playlist_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun PlaylistMenu(onRename: () -> Unit, onDelete: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // The Box is the menu's anchor, so it opens under the 3-dot button instead of the whole actions row.
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.playlist_rename)) },
                onClick = {
                    expanded = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.playlist_delete)) },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun PlaylistSongs(
    summary: PlaylistSummary,
    songs: List<Song>,
    totalDurationMs: Long,
    favoriteIds: Set<Long>,
    canRemove: Boolean,
    canReorder: Boolean,
    selection: SongSelection,
    onPlay: (Song) -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onAddToQueue: (Song) -> Unit,
    onRemove: (Song) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The dragged row moves in this local copy; the repository gets one move when the row is dropped.
    var shown by remember { mutableStateOf(songs) }
    var dragging by remember { mutableStateOf(false) }
    var dragSongId by remember { mutableLongStateOf(0L) }
    var dragBase by remember { mutableStateOf(emptyList<Long>()) }
    val latestSongs by rememberUpdatedState(songs)
    LaunchedEffect(songs) {
        if (!dragging) shown = songs
    }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = from.index - HEADER_ITEMS
        val toIndex = to.index - HEADER_ITEMS
        if (fromIndex in shown.indices && toIndex in shown.indices) {
            shown = shown.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }

    LazyColumn(modifier.fillMaxSize(), state = listState) {
        item(key = "header", contentType = "header") {
            PlaylistHeader(summary, songs.size, totalDurationMs, onPlay = onPlayAll, onShuffle = onShuffle)
        }
        if (shown.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                Text(
                    text = stringResource(R.string.playlist_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
        }
        items(shown, key = { it.id }, contentType = { "song" }) { song ->
            val rowSelection = if (selection.isActive) {
                RowSelection(selected = song.id in selection.ids, onToggle = { selection.toggle(song.id) })
            } else {
                null
            }
            val onRemoveRow = if (canRemove) ({ onRemove(song) }) else null
            if (canReorder) {
                ReorderableItem(reorderState, key = song.id) { isDragging ->
                    PlaylistSongRow(
                        song = song,
                        isFavorite = song.id in favoriteIds,
                        selection = rowSelection,
                        onPlay = { onPlay(song) },
                        onAddToQueue = { onAddToQueue(song) },
                        onSelect = { selection.start(song.id) },
                        onRemove = onRemoveRow,
                        onOpenAlbum = onOpenAlbum,
                        onOpenArtist = onOpenArtist,
                        modifier = Modifier.background(
                            if (isDragging) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                        ),
                        dragHandle = if (selection.isActive) {
                            null
                        } else {
                            {
                                IconButton(
                                    modifier = Modifier.draggableHandle(
                                        onDragStarted = {
                                            dragging = true
                                            dragSongId = song.id
                                            dragBase = shown.map { it.id }
                                        },
                                        onDragStopped = {
                                            dragging = false
                                            val move = dropMove(dragBase, latestSongs.map { it.id }, shown.map { it.id }, dragSongId)
                                            if (move != null) {
                                                onMove(move.first, move.second)
                                            } else {
                                                // Nothing will change in the database, so no new list arrives:
                                                // snap back to the stored order here.
                                                shown = latestSongs
                                            }
                                        },
                                    ),
                                    onClick = {},
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_drag_handle),
                                        contentDescription = stringResource(R.string.playlist_drag_handle, song.title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                    )
                }
            } else {
                PlaylistSongRow(
                    song = song,
                    isFavorite = song.id in favoriteIds,
                    selection = rowSelection,
                    onPlay = { onPlay(song) },
                    onAddToQueue = { onAddToQueue(song) },
                    onSelect = { selection.start(song.id) },
                    onRemove = onRemoveRow,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    dragHandle = null,
                )
            }
        }
    }
}

@Composable
private fun PlaylistSongRow(
    song: Song,
    isFavorite: Boolean,
    selection: RowSelection?,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onSelect: () -> Unit,
    onRemove: (() -> Unit)?,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    dragHandle: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SongRow(
            song = song,
            onClick = onPlay,
            onAddToQueue = onAddToQueue,
            modifier = Modifier.weight(1f),
            isFavorite = isFavorite,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            selection = selection,
            onSelect = onSelect,
            onRemoveFromPlaylist = onRemove,
        )
        dragHandle?.invoke()
    }
}

@Composable
private fun PlaylistHeader(
    summary: PlaylistSummary,
    songCount: Int,
    totalDurationMs: Long,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = playlistLabel(summary),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(
                R.string.separated_pair,
                pluralStringResource(R.plurals.song_count, songCount, songCount),
                formatDuration(totalDurationMs),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        PlayShuffleButtons(onPlay = onPlay, onShuffle = onShuffle, modifier = Modifier.padding(top = 8.dp))
    }
}

/**
 * The (from, to) move for a drop of [songId], or null when the drop changes nothing. [base] is the list the
 * drag started from, [latest] the stored list now and [shown] the list after the drag. When the stored list
 * changed during the drag (a sync, another write), the indices no longer mean the same songs, so the drop is
 * ignored and the list snaps back.
 */
internal fun dropMove(base: List<Long>, latest: List<Long>, shown: List<Long>, songId: Long): Pair<Int, Int>? {
    if (base != latest) return null
    val from = base.indexOf(songId)
    val to = shown.indexOf(songId)
    return if (from >= 0 && to >= 0 && from != to) from to to else null
}
