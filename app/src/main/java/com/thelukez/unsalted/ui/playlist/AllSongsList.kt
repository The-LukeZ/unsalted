package com.thelukez.unsalted.ui.playlist

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.sort.SongSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.domain.sort.alphabetSections
import com.thelukez.unsalted.domain.sort.isNameSort
import com.thelukez.unsalted.domain.sort.sortKey
import com.thelukez.unsalted.ui.components.AlphabetScroller
import com.thelukez.unsalted.ui.components.RowSelection
import com.thelukez.unsalted.ui.components.SongRow
import com.thelukez.unsalted.ui.components.SongSelection
import kotlinx.coroutines.launch

/**
 * The All songs playlist's list (the former Songs tab): [header], then the songs in [sort] order, with the
 * A-Z fast scroller on name sorts. Rows swipe to queue, long-press for options and join [selection].
 */
@Composable
fun AllSongsList(
    songs: List<Song>,
    sort: SortOrder<SongSortField>,
    onPlay: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    favoriteIds: Set<Long>,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    selection: SongSelection,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showAlphabet = sort.isNameSort()
    val sections = remember(songs, sort) {
        if (showAlphabet) alphabetSections(songs.map { it.sortKey(sort.field) }) else emptyList()
    }
    Row(modifier) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = listState) {
            item(key = "header", contentType = "header") { header() }
            items(songs, key = { it.id }, contentType = { "song" }) { song ->
                SongRow(
                    song = song,
                    onClick = { onPlay(song) },
                    onAddToQueue = { onAddToQueue(song) },
                    isFavorite = song.id in favoriteIds,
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
        if (showAlphabet) {
            AlphabetScroller(
                sections = sections,
                // Section indices count songs; the header sits in front of them.
                onJump = { index -> scope.launch { listState.scrollToItem(index + HEADER_ITEMS) } },
                visible = listState.canScrollForward || listState.canScrollBackward,
            )
        }
    }
}
