package com.thelukez.unsalted.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary

@Composable
fun artistLabel(name: String?): String = name ?: stringResource(R.string.unknown_artist)

@Composable
fun albumLabel(title: String?): String = title ?: stringResource(R.string.unknown_album)

@Composable
fun albumArtistLabel(album: Album): String =
    if (album.isVariousArtists) stringResource(R.string.various_artists) else artistLabel(album.artist)

/** The user's name for a user playlist, a string for the built-in ones. */
@Composable
fun playlistLabel(playlist: PlaylistSummary): String = playlist.name ?: when (playlist.key) {
    PlaylistKey.AllSongs -> stringResource(R.string.playlist_all_songs)
    PlaylistKey.Favorites -> stringResource(R.string.playlist_favorites)
    PlaylistKey.RecentlyAdded -> stringResource(R.string.playlist_recently_added)
    PlaylistKey.MostPlayed -> stringResource(R.string.playlist_most_played)
    PlaylistKey.RecentlyPlayed -> stringResource(R.string.playlist_recently_played)
    is PlaylistKey.User -> ""
}

/** Formats a duration as `m:ss`; minutes keep counting past an hour. */
fun formatDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0) / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
