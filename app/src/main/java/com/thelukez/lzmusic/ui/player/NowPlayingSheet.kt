package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.thelukez.lzmusic.R

/**
 * The "more options" sheet of the Now Playing screen. The caller decides what each row does and
 * when to close the sheet; [onDismiss] runs on swipe-down and tap outside.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    onEqualizer: () -> Unit,
    onSleepTimer: () -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit,
    onShare: () -> Unit,
    showClearQueue: Boolean,
    onClearQueue: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetRow(R.drawable.ic_equalizer, R.string.sheet_equalizer, onEqualizer)
        SheetRow(R.drawable.ic_timer, R.string.sheet_sleep_timer, onSleepTimer)
        SheetRow(R.drawable.ic_album, R.string.go_to_album, onGoToAlbum)
        SheetRow(R.drawable.ic_person, R.string.go_to_artist, onGoToArtist)
        SheetRow(R.drawable.ic_share, R.string.share, onShare)
        if (showClearQueue) SheetRow(R.drawable.ic_playlist_remove, R.string.clear_user_queue, onClearQueue)
    }
}

@Composable
private fun SheetRow(icon: Int, label: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(painter = painterResource(icon), contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
