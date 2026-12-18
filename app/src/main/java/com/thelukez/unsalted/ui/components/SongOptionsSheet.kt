package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.ui.playlist.rememberAddToPlaylist

/**
 * Options of a song row, opened by a long-press. Returns the function that opens the sheet and emits
 * the sheet while it is open. The long-press haptic tick comes from `combinedClickable` itself, so it is not
 * repeated here.
 *
 * [onOpenAlbum] / [onOpenArtist] are null on the screen that already is that album or artist, which hides the
 * row so a song never navigates to where it already is. [onSelect] (starts selection mode with this song) and
 * [onRemoveFromPlaylist] are null where they do not apply, which hides their rows. Every action closes the sheet first.
 *
 * The first row adds the song to the favorites, or removes it when [isFavorite]. It flips the song through
 * [LocalToggleFavorite] and is hidden when the app root did not provide one. The "Edit tags" row below Add to
 * playlist works the same way through [LocalEditTags].
 */
@Composable
fun rememberSongOptions(
    song: Song,
    onAddToQueue: () -> Unit,
    onOpenAlbum: ((Long) -> Unit)?,
    onOpenArtist: ((String) -> Unit)?,
    onSelect: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    isFavorite: Boolean = false,
): () -> Unit {
    val context = LocalContext.current
    // Saved, so the sheet stays open across rotation and the process-death restore of the hosting list item.
    var visible by rememberSaveable { mutableStateOf(false) }
    val addToPlaylist = rememberAddToPlaylist()
    val toggleFavorite = LocalToggleFavorite.current
    val editTags = LocalEditTags.current
    if (visible) {
        SongOptionsSheet(
            song = song,
            isFavorite = isFavorite,
            onToggleFavorite = toggleFavorite?.let { toggle ->
                {
                    visible = false
                    toggle(song.id)
                }
            },
            onAddToQueue = {
                visible = false
                onAddToQueue()
                showAddedToQueueToast(context)
            },
            onAddToPlaylist = {
                visible = false
                addToPlaylist(listOf(song.id))
            },
            onEditTags = editTags?.let { edit ->
                {
                    visible = false
                    edit(listOf(song.id))
                }
            },
            onSelect = onSelect?.let { select ->
                {
                    visible = false
                    select()
                }
            },
            onRemoveFromPlaylist = onRemoveFromPlaylist?.let { remove ->
                {
                    visible = false
                    remove()
                }
            },
            onShare = {
                visible = false
                shareSong(context, song.id, song.title, song.mimeType)
            },
            onGoToAlbum = onOpenAlbum?.let { open ->
                {
                    visible = false
                    open(song.albumId)
                }
            },
            onGoToArtist = onOpenArtist?.let { open ->
                {
                    visible = false
                    open(song.artistKey)
                }
            },
            onDismiss = { visible = false },
        )
    }
    return { visible = true }
}

/** Same look as the Now Playing sheet, with the song's title and artist on top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SongOptionsSheet(
    song: Song,
    isFavorite: Boolean,
    onToggleFavorite: (() -> Unit)?,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditTags: (() -> Unit)?,
    onSelect: (() -> Unit)?,
    onRemoveFromPlaylist: (() -> Unit)?,
    onShare: () -> Unit,
    onGoToAlbum: (() -> Unit)?,
    onGoToArtist: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        // Scrolls, so the lower rows stay reachable at a large font size.
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = artistLabel(song.artist),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onToggleFavorite != null) {
                if (isFavorite) {
                    SheetRow(R.drawable.ic_favorite, R.string.button_remove_from_favorites, onToggleFavorite)
                } else {
                    SheetRow(R.drawable.ic_favorite_border, R.string.button_add_to_favorites, onToggleFavorite)
                }
            }
            SheetRow(R.drawable.ic_queue_add, R.string.add_to_queue, onAddToQueue)
            SheetRow(R.drawable.ic_queue_music, R.string.add_to_playlist, onAddToPlaylist)
            if (onEditTags != null) SheetRow(R.drawable.ic_edit, R.string.edit_tags, onEditTags)
            if (onSelect != null) SheetRow(R.drawable.ic_check_circle, R.string.select, onSelect)
            if (onRemoveFromPlaylist != null) {
                SheetRow(R.drawable.ic_playlist_remove, R.string.remove_from_playlist, onRemoveFromPlaylist)
            }
            SheetRow(R.drawable.ic_share, R.string.share, onShare)
            if (onGoToAlbum != null) SheetRow(R.drawable.ic_album, R.string.go_to_album, onGoToAlbum)
            if (onGoToArtist != null) SheetRow(R.drawable.ic_person, R.string.go_to_artist, onGoToArtist)
        }
    }
}
