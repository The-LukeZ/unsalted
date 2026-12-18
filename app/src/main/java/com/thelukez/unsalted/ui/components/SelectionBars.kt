package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.thelukez.unsalted.R

/** Replaces the screen's top bar while songs are selected: close, "N selected" and select all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    count: Int,
    onSelectAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = { Text(pluralStringResource(R.plurals.selected_count, count, count)) },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.selection_close),
                )
            }
        },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(
                    painterResource(R.drawable.ic_select_all),
                    contentDescription = stringResource(R.string.select_all),
                )
            }
        },
        modifier = modifier,
    )
}

/** Actions on the selected songs. Remove and edit tags are shown only when [onRemove] and [onEditTags] are not null. */
@Composable
fun SelectionActionBar(
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onEditTags: (() -> Unit)? = null,
) {
    BottomAppBar(modifier = modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            ActionButton(R.drawable.ic_play, R.string.play, onPlay)
            ActionButton(R.drawable.ic_queue_add, R.string.add_to_queue, onAddToQueue)
            ActionButton(R.drawable.ic_queue_music, R.string.add_to_playlist, onAddToPlaylist)
            if (onRemove != null) ActionButton(R.drawable.ic_playlist_remove, R.string.remove_from_playlist, onRemove)
            if (onEditTags != null) ActionButton(R.drawable.ic_edit, R.string.edit_tags, onEditTags)
        }
    }
}

@Composable
private fun ActionButton(icon: Int, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), contentDescription = stringResource(label))
    }
}
