package com.thelukez.lzmusic.ui.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.ui.components.SongRow

@Composable
fun SongsTab(songs: List<Song>, modifier: Modifier = Modifier) {
    LazyColumn(modifier) {
        items(songs, key = { it.id }, contentType = { "song" }) { song ->
            // Playback arrives in Plan 2.
            SongRow(song = song, onClick = {})
        }
    }
}
