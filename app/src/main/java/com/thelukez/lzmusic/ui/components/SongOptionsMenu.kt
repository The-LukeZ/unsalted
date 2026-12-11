package com.thelukez.lzmusic.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.thelukez.lzmusic.R

/**
 * Trailing "More options" button of a song row, with "Add to queue" and "Share". The menu shares a [Box] with
 * the button, so it opens at the button instead of at the row's edge.
 */
@Composable
fun SongOptionsMenu(onAddToQueue: () -> Unit, onShare: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_to_queue)) },
                leadingIcon = {
                    Icon(painter = painterResource(R.drawable.ic_queue_add), contentDescription = null)
                },
                onClick = {
                    expanded = false
                    onAddToQueue()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.share)) },
                leadingIcon = {
                    Icon(painter = painterResource(R.drawable.ic_share), contentDescription = null)
                },
                onClick = {
                    expanded = false
                    onShare()
                },
            )
        }
    }
}
