package com.thelukez.unsalted.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.ui.components.ArtworkImage
import com.thelukez.unsalted.ui.components.playlistLabel

/** The built-in playlists in their fixed order, then the user's playlists in the order given. */
@Composable
fun PlaylistsTab(
    builtIns: List<PlaylistSummary>,
    userPlaylists: List<PlaylistSummary>,
    onOpenPlaylist: (PlaylistKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier) {
        items(builtIns, key = { it.key.toString() }, contentType = { "playlist" }) { playlist ->
            PlaylistRow(playlist, onClick = { onOpenPlaylist(playlist.key) })
        }
        items(userPlaylists, key = { it.key.toString() }, contentType = { "playlist" }) { playlist ->
            PlaylistRow(playlist, onClick = { onOpenPlaylist(playlist.key) })
        }
    }
}

@Composable
private fun PlaylistRow(playlist: PlaylistSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val coverModifier = Modifier.size(48.dp).clip(RoundedCornerShape(4.dp))
        if (playlist.coverAlbumId != null) {
            ArtworkImage(albumId = playlist.coverAlbumId, contentDescription = null, modifier = coverModifier)
        } else {
            Box(coverModifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_queue_music),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxSize(0.5f),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlistLabel(playlist),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(R.plurals.song_count, playlist.songCount, playlist.songCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
