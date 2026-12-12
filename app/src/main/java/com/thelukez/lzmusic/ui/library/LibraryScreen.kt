package com.thelukez.lzmusic.ui.library

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.sort.AlbumSortField
import com.thelukez.lzmusic.data.repository.CreateResult
import com.thelukez.lzmusic.domain.model.PlaylistKey
import com.thelukez.lzmusic.domain.sort.ArtistSortField
import com.thelukez.lzmusic.domain.sort.PlaylistSortField
import com.thelukez.lzmusic.domain.sort.SongSortField
import com.thelukez.lzmusic.ui.components.SelectionActionBar
import com.thelukez.lzmusic.ui.components.SelectionTopBar
import com.thelukez.lzmusic.ui.components.rememberSongSelection
import com.thelukez.lzmusic.ui.components.selectedInListOrder
import com.thelukez.lzmusic.ui.playlist.PlaylistNameDialog
import com.thelukez.lzmusic.ui.playlist.playlistNameErrorText
import com.thelukez.lzmusic.ui.playlist.rememberAddToPlaylist
import kotlinx.coroutines.launch

private enum class LibraryTab(@param:StringRes val label: Int) {
    Songs(R.string.tab_songs),
    Albums(R.string.tab_albums),
    Artists(R.string.tab_artists),
    Folders(R.string.tab_folders),
    Playlists(R.string.tab_playlists),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenPlaylist: (PlaylistKey) -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tabs = LibraryTab.entries
    val pagerState = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val selection = rememberSongSelection(state.songs)
    val addToPlaylist = rememberAddToPlaylist(onAdded = selection::clear)
    var showNewPlaylist by rememberSaveable { mutableStateOf(false) }
    // Back leaves selection mode first.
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
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    actions = {
                        IconButton(onClick = onOpenSearch) {
                            Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.search))
                        }
                        when (tabs[pagerState.currentPage]) {
                            LibraryTab.Songs -> SortMenu(
                                order = state.songSort,
                                fields = SongSortField.entries,
                                labelOf = { it.label() },
                                onChange = viewModel::setSongSort,
                            )
                            LibraryTab.Albums -> SortMenu(
                                order = state.albumSort,
                                fields = AlbumSortField.entries,
                                labelOf = { it.label() },
                                onChange = viewModel::setAlbumSort,
                            )
                            LibraryTab.Artists -> SortMenu(
                                order = state.artistSort,
                                fields = ArtistSortField.entries,
                                labelOf = { it.label() },
                                onChange = viewModel::setArtistSort,
                            )
                            LibraryTab.Folders -> Unit
                            LibraryTab.Playlists -> {
                                IconButton(onClick = { showNewPlaylist = true }) {
                                    Icon(painterResource(R.drawable.ic_queue_add), contentDescription = stringResource(R.string.new_playlist))
                                }
                                SortMenu(
                                    order = state.playlistSort,
                                    fields = PlaylistSortField.entries,
                                    labelOf = { it.label() },
                                    onChange = viewModel::setPlaylistSort,
                                )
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
                        viewModel.playSongs(selectedInListOrder(state.songs, selection.ids))
                        selection.clear()
                    },
                    onAddToQueue = {
                        viewModel.addToQueue(selectedInListOrder(state.songs, selection.ids))
                        Toast.makeText(context, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
                        selection.clear()
                    },
                    onAddToPlaylist = { addToPlaylist(selectedInListOrder(state.songs, selection.ids).map { it.id }) },
                    onRemove = null,
                )
            }
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryScrollableTabRow(
                selectedTabIndex = pagerState.currentPage,
                edgePadding = 8.dp,
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        enabled = !selection.isActive,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        text = { Text(stringResource(tab.label)) },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (state.isSyncing) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (state.showEmpty) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.library_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    key = { tabs[it].name },
                    userScrollEnabled = !selection.isActive,
                ) { page ->
                    when (tabs[page]) {
                        LibraryTab.Songs -> SongsTab(
                            songs = state.songs,
                            sort = state.songSort,
                            onPlay = viewModel::playSong,
                            onAddToQueue = viewModel::addToQueue,
                            favoriteIds = state.favoriteIds,
                            onOpenAlbum = onOpenAlbum,
                            onOpenArtist = onOpenArtist,
                            selection = selection,
                            modifier = Modifier.fillMaxSize(),
                        )
                        LibraryTab.Albums -> AlbumsTab(state.albums, state.albumSort, onOpenAlbum, Modifier.fillMaxSize())
                        LibraryTab.Artists -> ArtistsTab(state.artists, state.artistSort, onOpenArtist, Modifier.fillMaxSize())
                        LibraryTab.Folders -> FoldersTab(
                            rootFolders = state.rootFolders,
                            rootSongs = state.rootSongs,
                            onOpenFolder = onOpenFolder,
                            onPlay = viewModel::playRootFolderSong,
                            onAddToQueue = viewModel::addToQueue,
                            favoriteIds = state.favoriteIds,
                            onOpenAlbum = onOpenAlbum,
                            onOpenArtist = onOpenArtist,
                            modifier = Modifier.fillMaxSize(),
                        )
                        LibraryTab.Playlists -> PlaylistsTab(
                            builtIns = state.builtInPlaylists,
                            userPlaylists = state.userPlaylists,
                            onOpenPlaylist = onOpenPlaylist,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
    if (showNewPlaylist) {
        PlaylistNameDialog(
            title = stringResource(R.string.new_playlist),
            initial = "",
            existingNames = state.userPlaylists
                .mapNotNull { p -> (p.key as? PlaylistKey.User)?.let { it.id to p.name.orEmpty() } }
                .toMap(),
            exceptId = null,
            onConfirm = { name ->
                showNewPlaylist = false
                scope.launch {
                    // The dialog checks the name, so this only happens when another playlist took it meanwhile.
                    val result = viewModel.createPlaylist(name)
                    if (result is CreateResult.Invalid) {
                        Toast.makeText(context, playlistNameErrorText(context.resources, result.error), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showNewPlaylist = false },
        )
    }
}
