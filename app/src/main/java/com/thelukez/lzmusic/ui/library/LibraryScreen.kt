package com.thelukez.lzmusic.ui.library

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.sort.AlbumSortField
import com.thelukez.lzmusic.data.repository.CreateResult
import com.thelukez.lzmusic.domain.LibraryTab
import com.thelukez.lzmusic.domain.LibraryTabOrder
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

/**
 * The library: tabs in the user's order, with the tab bar at the bottom of the screen.
 *
 * [miniPlayerSpace] is the height of the mini-player, which the app shell docks directly above
 * this screen's bottom bar (0 while no song is loaded). [onBottomBarHeightChange] reports the
 * bottom bar's height, navigation bar included, so the shell can raise the mini-player by it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenPlaylist: (PlaylistKey) -> Unit,
    onOpenSearch: () -> Unit,
    miniPlayerSpace: Dp,
    onBottomBarHeightChange: (Dp) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Null until the stored order is read; the pager waits for it so the first tab is the user's first.
    val tabOrder by viewModel.tabOrder.collectAsStateWithLifecycle()
    val tabs = tabOrder ?: LibraryTabOrder.Default
    val pagerState = rememberPagerState { tabs.size }
    // The open tab by identity, so a new order keeps the user on the same tab. Null opens the first tab.
    var openTab by rememberSaveable { mutableStateOf<LibraryTab?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val selection = rememberSongSelection(state.songs)
    val addToPlaylist = rememberAddToPlaylist(onAdded = selection::clear)
    var showNewPlaylist by rememberSaveable { mutableStateOf(false) }
    var showTabOrder by rememberSaveable { mutableStateOf(false) }
    // Back leaves selection mode first.
    BackHandler(selection.isActive) { selection.clear() }

    // Restarts for each new order: move to the open tab's new page, then follow the user's paging.
    LaunchedEffect(tabOrder) {
        val order = tabOrder ?: return@LaunchedEffect
        val target = openTab?.let(order::indexOf)?.takeIf { it >= 0 } ?: 0
        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        snapshotFlow { pagerState.currentPage }.collect { openTab = order.getOrNull(it) }
    }
    val currentTab = if (tabOrder != null) tabs.getOrNull(pagerState.currentPage) else null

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
                        when (currentTab) {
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
                            LibraryTab.Folders, null -> Unit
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
                        LibraryOverflowMenu(onEditTabOrder = { showTabOrder = true }, enabled = tabOrder != null)
                    },
                )
            }
        },
        bottomBar = {
            Column {
                // The app shell draws the mini-player over this space.
                Spacer(Modifier.height(miniPlayerSpace))
                Box(Modifier.onSizeChanged { onBottomBarHeightChange(with(density) { it.height.toDp() }) }) {
                    // Selection actions take the tab bar's place; swiping between tabs is off meanwhile.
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
                    } else {
                        LibraryTabBar(
                            tabs = tabOrder,
                            selectedIndex = pagerState.currentPage,
                            onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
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
            } else if (tabOrder != null) {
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
    if (showTabOrder) {
        TabOrderDialog(
            current = tabs,
            onConfirm = { order ->
                showTabOrder = false
                viewModel.setTabOrder(order)
            },
            onDismiss = { showTabOrder = false },
        )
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

@Composable
private fun LibraryOverflowMenu(onEditTabOrder: () -> Unit, enabled: Boolean) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // The Box is the menu's anchor, so it opens under the 3-dot button instead of the whole actions row.
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.edit_tab_order)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_drag_handle), contentDescription = null) },
                onClick = {
                    expanded = false
                    onEditTabOrder()
                },
            )
        }
    }
}
