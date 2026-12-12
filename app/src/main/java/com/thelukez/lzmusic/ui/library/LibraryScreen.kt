package com.thelukez.lzmusic.ui.library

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.sort.AlbumSortField
import com.thelukez.lzmusic.domain.sort.ArtistSortField
import com.thelukez.lzmusic.domain.sort.SongSortField
import kotlinx.coroutines.launch

private enum class LibraryTab(@param:StringRes val label: Int) {
    Songs(R.string.tab_songs),
    Albums(R.string.tab_albums),
    Artists(R.string.tab_artists),
    Folders(R.string.tab_folders),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tabs = LibraryTab.entries
    val pagerState = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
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
                    }
                },
            )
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
                    }
                }
            }
        }
    }
}
