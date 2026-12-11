package com.thelukez.lzmusic.ui.components

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.thelukez.lzmusic.R

/** Trailing "More options" button of a song row, with "Play next" and "Add to queue". */
@Composable
fun SongOptionsMenu(onPlayNext: () -> Unit, onAddToQueue: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }) {
        Icon(
            painter = painterResource(R.drawable.ic_more_vert),
            contentDescription = stringResource(R.string.more_options),
        )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.play_next)) },
            onClick = {
                expanded = false
                onPlayNext()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.add_to_queue)) },
            onClick = {
                expanded = false
                onAddToQueue()
            },
        )
    }
}
