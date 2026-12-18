package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil3.compose.AsyncImage
import com.thelukez.unsalted.R
import com.thelukez.unsalted.data.artwork.AlbumArt
import com.thelukez.unsalted.data.artwork.CoverVersions
import com.thelukez.unsalted.data.artwork.SongArt
import com.thelukez.unsalted.ui.theme.OnDarkVariant
import com.thelukez.unsalted.ui.theme.SurfaceContainerHigh
import kotlinx.coroutines.flow.StateFlow

/**
 * The cover versions ([com.thelukez.unsalted.data.artwork.ArtworkVersions.versions]), provided at the app root so a
 * cover edit reloads every [SongArtworkImage] of the edited songs and [ArtworkImage] of their albums. Null
 * (previews, tests) means version 0.
 */
val LocalArtworkVersions = staticCompositionLocalOf<StateFlow<CoverVersions>?> { null }

/** Album cover, for album views (grid, header, album search results, playlist covers). */
@Composable
fun ArtworkImage(albumId: Long, contentDescription: String?, modifier: Modifier = Modifier) {
    val version = LocalArtworkVersions.current?.collectAsState()?.value?.album(albumId) ?: 0
    CoverImage(AlbumArt(albumId, version), contentDescription, modifier)
}

/**
 * A song's own cover (its embedded picture), for song rows, the queue and the player. [darkPlaceholder] keeps the
 * no-art placeholder dark whatever the theme, for the always-dark player surfaces.
 */
@Composable
fun SongArtworkImage(
    songId: Long,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    darkPlaceholder: Boolean = false,
) {
    val version = LocalArtworkVersions.current?.collectAsState()?.value?.song(songId) ?: 0
    CoverImage(SongArt(songId, version), contentDescription, modifier, darkPlaceholder)
}

/**
 * A music note sits under the image, so it shows while loading and when there is no art; the loaded cover draws
 * over it.
 */
@Composable
private fun CoverImage(
    model: Any,
    contentDescription: String?,
    modifier: Modifier,
    darkPlaceholder: Boolean = false,
) {
    Box(
        modifier = modifier.background(
            if (darkPlaceholder) SurfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_music_note),
            contentDescription = null,
            tint = if (darkPlaceholder) OnDarkVariant else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize(0.4f),
        )
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
