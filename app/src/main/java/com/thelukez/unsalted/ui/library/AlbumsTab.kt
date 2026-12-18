package com.thelukez.unsalted.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.sort.AlbumSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.domain.sort.alphabetSections
import com.thelukez.unsalted.domain.sort.isNameSort
import com.thelukez.unsalted.domain.sort.sortKey
import com.thelukez.unsalted.ui.components.AlbumCard
import com.thelukez.unsalted.ui.components.AlphabetScroller
import kotlinx.coroutines.launch

@Composable
fun AlbumsTab(
    albums: List<Album>,
    sort: SortOrder<AlbumSortField>,
    onOpenAlbum: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showAlphabet = sort.isNameSort()
    val sections = remember(albums, sort) {
        if (showAlphabet) alphabetSections(albums.map { it.sortKey(sort.field) }) else emptyList()
    }
    Row(modifier) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxHeight(),
            state = gridState,
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.id }, contentType = { "album" }) { album ->
                AlbumCard(album = album, onClick = { onOpenAlbum(album.id) })
            }
        }
        if (showAlphabet) {
            AlphabetScroller(
                sections = sections,
                onJump = { index -> scope.launch { gridState.scrollToItem(index) } },
                visible = gridState.canScrollForward || gridState.canScrollBackward,
            )
        }
    }
}
