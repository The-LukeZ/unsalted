package com.thelukez.lzmusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.model.Song

/** Selection mode state of one row: whether it is [selected] and what a tap or long-press does ([onToggle]). */
@Immutable
data class RowSelection(val selected: Boolean, val onToggle: () -> Unit)

/**
 * Background, tap, long-press and checkbox semantics shared by the song rows. Outside selection mode a tap runs
 * [onClick] and a long-press runs [onOpenOptions]; in selection mode both toggle the row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.songRowInteraction(
    selection: RowSelection?,
    onClick: () -> Unit,
    onOpenOptions: () -> Unit,
    playback: RowPlayback = RowPlayback.None,
): Modifier {
    val optionsLabel = stringResource(R.string.song_options)
    // The playing marker is hidden on a selected row, so only an unselected playing row announces it.
    val checkedState = selection?.let {
        stringResource(
            when {
                it.selected -> R.string.row_selected
                playback != RowPlayback.None -> R.string.row_not_selected_now_playing
                else -> R.string.row_not_selected
            },
        )
    }
    val nowPlayingState = stringResource(R.string.row_now_playing)
    // The playing tint fades in and out; a selected row shows the selection colour instead.
    val playingTint by animateColorAsState(
        targetValue = if (playback != RowPlayback.None) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            Color.Transparent
        },
        label = "playingTint",
    )
    return this
        .background(
            if (selection?.selected == true) MaterialTheme.colorScheme.secondaryContainer else playingTint,
        )
        .combinedClickable(
            onLongClickLabel = if (selection == null) optionsLabel else null,
            onLongClick = selection?.onToggle ?: onOpenOptions,
            onClick = selection?.onToggle ?: onClick,
        )
        .then(
            when {
                selection != null -> Modifier.semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(selection.selected)
                    stateDescription = checkedState.orEmpty()
                }
                playback != RowPlayback.None -> Modifier.semantics { stateDescription = nowPlayingState }
                else -> Modifier
            },
        )
}

/**
 * A library song row. Tap plays; long-press opens the options sheet (add to queue, add to playlist, select,
 * share, go to album / artist); a start-to-end swipe adds to the queue. [onOpenAlbum] / [onOpenArtist] are null
 * on the screen of that album or artist, which hides the matching sheet row.
 *
 * [onSelect] starts selection mode and [onRemoveFromPlaylist] removes the song from the playlist on screen; null
 * hides the matching sheet row. While [selection] is not null the row is in selection mode: tap and long-press
 * toggle it, the swipe is off, and the row shows and announces whether it is checked.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onOpenAlbum: ((Long) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    selection: RowSelection? = null,
    onSelect: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
) {
    val openOptions = rememberSongOptions(
        song, onAddToQueue, onOpenAlbum, onOpenArtist, onSelect, onRemoveFromPlaylist, isFavorite = isFavorite,
    )
    val playback = rememberRowPlayback(song.id)
    SwipeToQueueRow(onAddToQueue = onAddToQueue, modifier = modifier, enabled = selection == null) { swipeModifier ->
        Row(
            modifier = swipeModifier
                .fillMaxWidth()
                .songRowInteraction(selection, onClick = onClick, onOpenOptions = openOptions, playback = playback)
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                SongArtworkImage(
                    songId = song.id,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(4.dp)),
                )
                if (playback != RowPlayback.None && selection?.selected != true) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayingIndicator(playback, color = Color.White)
                    }
                }
                if (selection?.selected == true) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(4.dp),
                    )
                }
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
                    text = stringResource(
                        R.string.separated_pair,
                        artistLabel(song.artist),
                        albumLabel(song.album),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isFavorite) {
                Spacer(Modifier.width(8.dp))
                FavoriteMarker()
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
