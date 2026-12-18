package com.thelukez.unsalted.ui.library

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.sort.ArtistSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.domain.sort.alphabetSections
import com.thelukez.unsalted.domain.sort.isNameSort
import com.thelukez.unsalted.ui.components.AlphabetScroller
import com.thelukez.unsalted.ui.components.ArtistRow
import kotlinx.coroutines.launch

@Composable
fun ArtistsTab(
    artists: List<Artist>,
    sort: SortOrder<ArtistSortField>,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showAlphabet = sort.isNameSort()
    val sections = remember(artists, sort) {
        if (showAlphabet) alphabetSections(artists.map { it.key }) else emptyList()
    }
    Row(modifier) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = listState) {
            items(artists, key = { it.key }, contentType = { "artist" }) { artist ->
                ArtistRow(artist = artist, onClick = { onOpenArtist(artist.key) })
            }
        }
        if (showAlphabet) {
            AlphabetScroller(
                sections = sections,
                onJump = { index -> scope.launch { listState.scrollToItem(index) } },
                visible = listState.canScrollForward || listState.canScrollBackward,
            )
        }
    }
}
