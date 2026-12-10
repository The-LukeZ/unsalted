package com.thelukez.lzmusic.ui.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.ui.components.ArtistRow

@Composable
fun ArtistsTab(artists: List<Artist>, onOpenArtist: (String) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier) {
        items(artists, key = { it.key }, contentType = { "artist" }) { artist ->
            ArtistRow(artist = artist, onClick = { onOpenArtist(artist.key) })
        }
    }
}
