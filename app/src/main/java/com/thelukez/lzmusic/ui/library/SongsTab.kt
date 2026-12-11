package com.thelukez.lzmusic.ui.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.ui.components.SongRow

@Composable
fun SongsTab(
    songs: List<Song>,
    onPlay: (Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier) {
        itemsIndexed(songs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
            SongRow(
                song = song,
                onClick = { onPlay(index) },
                onPlayNext = { onPlayNext(song) },
                onAddToQueue = { onAddToQueue(song) },
            )
        }
    }
}
