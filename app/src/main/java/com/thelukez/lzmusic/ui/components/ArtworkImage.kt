package com.thelukez.lzmusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil3.compose.AsyncImage
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.data.artwork.AlbumArt
import kotlinx.coroutines.flow.StateFlow

/**
 * The album artwork versions ([com.thelukez.lzmusic.data.artwork.ArtworkVersions.versions]), provided at the app
 * root so a cover edit reloads every [ArtworkImage] of that album. Null (previews, tests) means version 0.
 */
val LocalArtworkVersions = staticCompositionLocalOf<StateFlow<Map<Long, Int>>?> { null }

/**
 * Album cover. A music note sits under the image, so it shows while loading and when the
 * album has no art; the loaded cover draws over it.
 */
@Composable
fun ArtworkImage(albumId: Long, contentDescription: String?, modifier: Modifier = Modifier) {
    val versions = LocalArtworkVersions.current?.collectAsState()?.value
    val version = versions?.get(albumId) ?: 0
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_music_note),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize(0.4f),
        )
        AsyncImage(
            model = AlbumArt(albumId, version),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
