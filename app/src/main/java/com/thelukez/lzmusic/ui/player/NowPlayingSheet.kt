package com.thelukez.lzmusic.ui.player

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.ui.components.SheetRow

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
