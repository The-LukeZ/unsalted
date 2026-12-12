package com.thelukez.lzmusic.ui.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.ui.components.SongRow

@Composable
fun SongsTab(
    songs: List<Song>,
    onPlay: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    favoriteIds: Set<Long>,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier) {
        items(songs, key = { it.id }, contentType = { "song" }) { song ->
            SongRow(
                song = song,
                onClick = { onPlay(song) },
                onAddToQueue = { onAddToQueue(song) },
                isFavorite = song.id in favoriteIds,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
            )
        }
    }
}
