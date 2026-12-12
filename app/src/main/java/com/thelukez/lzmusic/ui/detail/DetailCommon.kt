package com.thelukez.lzmusic.ui.detail

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.ui.components.RowSelection
import com.thelukez.lzmusic.ui.components.SelectionActionBar
import com.thelukez.lzmusic.ui.components.SongSelection
import com.thelukez.lzmusic.ui.components.selectedInListOrder

/** Top app bar with a back arrow, shared by the detail screens. [actions] go at the end. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                )
            }
        },
        actions = actions,
    )
}

/** "Play" and "Shuffle" buttons under a detail header. */
@Composable
internal fun PlayShuffleButtons(onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = onPlay, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.play))
        }
        OutlinedButton(onClick = onShuffle, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(painterResource(R.drawable.ic_shuffle), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.shuffle))
        }
    }
}

/** Shown when the album or artist was removed from the library while its page was open. */
@Composable
internal fun MissingMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The row's selection state while [SongSelection.isActive], else null (the row is not in selection mode). */
internal fun SongSelection.rowSelection(id: Long): RowSelection? =
    if (isActive) RowSelection(selected = id in ids, onToggle = { toggle(id) }) else null

/**
 * The bottom bar of a detail screen in selection mode: play, add to queue and add to playlist, with the
 * selected songs in the order of [songs]. Remove is not offered. Shows nothing outside selection mode.
 */
@Composable
internal fun DetailSelectionBar(
    selection: SongSelection,
    songs: List<Song>,
    onPlay: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (songIds: List<Long>) -> Unit,
) {
    if (!selection.isActive) return
    val context = LocalContext.current
    SelectionActionBar(
        onPlay = {
            onPlay(selectedInListOrder(songs, selection.ids))
            selection.clear()
        },
        onAddToQueue = {
            onAddToQueue(selectedInListOrder(songs, selection.ids))
            Toast.makeText(context, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
            selection.clear()
        },
        onAddToPlaylist = { onAddToPlaylist(selectedInListOrder(songs, selection.ids).map { it.id }) },
        onRemove = null,
    )
}
