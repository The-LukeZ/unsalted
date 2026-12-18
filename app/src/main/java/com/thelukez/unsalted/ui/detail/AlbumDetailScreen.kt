package com.thelukez.unsalted.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.ui.components.ArtworkImage
import com.thelukez.unsalted.ui.components.FavoriteMarker
import com.thelukez.unsalted.ui.components.PlayingIndicator
import com.thelukez.unsalted.ui.components.RowPlayback
import com.thelukez.unsalted.ui.components.RowSelection
import com.thelukez.unsalted.ui.components.SongSelection
import com.thelukez.unsalted.ui.components.SwipeToQueueRow
import com.thelukez.unsalted.ui.components.albumArtistLabel
import com.thelukez.unsalted.ui.components.albumLabel
import com.thelukez.unsalted.ui.components.artistLabel
import com.thelukez.unsalted.ui.components.favoriteMarkerSpacing
import com.thelukez.unsalted.ui.components.formatDuration
import com.thelukez.unsalted.ui.components.rememberEditTagsOfSongs
import com.thelukez.unsalted.ui.components.rememberRowPlayback
import com.thelukez.unsalted.ui.components.rememberSelectionChrome
import com.thelukez.unsalted.ui.components.rememberSongOptions
import com.thelukez.unsalted.ui.components.songRowInteraction

@Composable
fun AlbumDetailScreen(
    albumId: Long,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: AlbumDetailViewModel = hiltViewModel<AlbumDetailViewModel, AlbumDetailViewModel.Factory> {
        it.create(albumId)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val album = state.album
    val chrome = rememberSelectionChrome(
        songs = state.songs,
        onPlay = viewModel::playSongs,
        onAddToQueue = viewModel::addToQueue,
        onEditTags = rememberEditTagsOfSongs(),
    )
    val selection = chrome.selection

    Scaffold(
        topBar = { chrome.TopBar { DetailTopBar(title = "", onBack = onBack) } },
        bottomBar = { chrome.BottomBar() },
    ) { innerPadding ->
        when {
            album != null -> LazyColumn(Modifier.fillMaxSize().padding(innerPadding)) {
                item(key = "header", contentType = "header") {
                    AlbumHeader(
                        album = album,
                        artistKey = state.artistKey,
                        onOpenArtist = onOpenArtist,
                        onPlay = { viewModel.play() },
                        onShuffle = viewModel::shuffle,
                    )
                }
                trackList(
                    songs = state.songs,
                    showDiscs = state.discCount > 1,
                    selection = selection,
                    onPlay = { song -> viewModel.playFrom(song.id) },
                    onAddToQueue = viewModel::addToQueue,
                    favoriteIds = state.favoriteIds,
                    onOpenArtist = onOpenArtist,
                )
            }
            state.isLoaded -> MissingMessage(
                text = stringResource(R.string.album_missing),
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun AlbumHeader(
    album: Album,
    artistKey: String?,
    onOpenArtist: (String) -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ArtworkImage(
            albumId = album.id,
            contentDescription = null,
            modifier = Modifier.size(240.dp).clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = albumLabel(album.title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        val artistModifier = if (artistKey != null) {
            Modifier.clip(RoundedCornerShape(4.dp)).clickable { onOpenArtist(artistKey) }
        } else {
            Modifier
        }
        Text(
            text = albumArtistLabel(album),
            style = MaterialTheme.typography.titleMedium,
            color = if (artistKey != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = artistModifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
        Spacer(Modifier.height(4.dp))
        val songCount = pluralStringResource(R.plurals.song_count, album.songCount, album.songCount)
        Text(
            text = album.year?.let { stringResource(R.string.separated_pair, it.toString(), songCount) } ?: songCount,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PlayShuffleButtons(onPlay = onPlay, onShuffle = onShuffle, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Tracks in album order. A "Disc N" header starts each tagged disc when the album has more than one. */
private fun LazyListScope.trackList(
    songs: List<Song>,
    showDiscs: Boolean,
    selection: SongSelection,
    onPlay: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    favoriteIds: Set<Long>,
    onOpenArtist: (String) -> Unit,
) {
    val trackRow: @Composable (Song) -> Unit = { song ->
        TrackRow(
            song,
            { onPlay(song) },
            { onAddToQueue(song) },
            isFavorite = song.id in favoriteIds,
            onOpenArtist = onOpenArtist,
            selection = selection.rowSelection(song.id),
            onSelect = { selection.start(song.id) },
        )
    }
    if (!showDiscs) {
        items(songs, key = { it.id }, contentType = { "track" }) { song -> trackRow(song) }
        return
    }
    songs.groupBy { it.discNumber }.forEach { (disc, discSongs) ->
        if (disc != null) {
            item(key = "disc-$disc", contentType = "disc") {
                Text(
                    text = stringResource(R.string.disc_number, disc),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
        }
        items(discSongs, key = { it.id }, contentType = { "track" }) { song -> trackRow(song) }
    }
}

/**
 * An album track row, with the same gestures as [com.thelukez.unsalted.ui.components.SongRow]. There is no
 * "Go to album" row because the album screen is already that album; [onOpenArtist] is null to hide "Go to artist".
 * [onSelect] starts selection mode; while [selection] is not null the row is in selection mode, as for SongRow.
 */
@Composable
internal fun TrackRow(
    song: Song,
    onClick: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onOpenArtist: ((String) -> Unit)? = null,
    selection: RowSelection? = null,
    onSelect: (() -> Unit)? = null,
) {
    val openOptions = rememberSongOptions(
        song,
        onAddToQueue,
        onOpenAlbum = null,
        onOpenArtist = onOpenArtist,
        onSelect = onSelect,
        isFavorite = isFavorite,
    )
    val playback = rememberRowPlayback(song.id)
    SwipeToQueueRow(onAddToQueue = onAddToQueue, modifier = modifier, enabled = selection == null) { swipeModifier ->
        Row(
            modifier = swipeModifier
                .fillMaxWidth()
                .songRowInteraction(selection, onClick = onClick, onOpenOptions = openOptions, playback = playback)
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selection?.selected == true) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(min = 28.dp).size(20.dp),
                )
            } else if (playback != RowPlayback.None) {
                Box(Modifier.widthIn(min = 28.dp), contentAlignment = Alignment.CenterEnd) {
                    PlayingIndicator(playback)
                }
            } else {
                Text(
                    text = song.trackNumber?.toString() ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 28.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (playback != RowPlayback.None) MaterialTheme.colorScheme.primary else Color.Unspecified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artistLabel(song.artist),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isFavorite) {
                FavoriteMarker(Modifier.favoriteMarkerSpacing())
            }
            Spacer(Modifier.width(16.dp))
            Text(
                text = formatDuration(song.durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
    }
}
