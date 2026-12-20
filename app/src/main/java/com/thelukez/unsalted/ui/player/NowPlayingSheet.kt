package com.thelukez.unsalted.ui.player

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.thelukez.unsalted.R
import com.thelukez.unsalted.ui.components.SheetRow
import kotlinx.coroutines.launch

/**
 * The "more options" sheet of the Now Playing screen. The caller decides what each row does; a row slides
 * the sheet out first and runs its action after, and the action must remove the sheet from composition
 * (it is where the caller sets its "shown" flag to false). [onDismiss] runs on swipe-down and tap outside.
 * [onAddToPlaylist] is null when the current item has no library song, which hides the row; [onEditTags],
 * [onGoToAlbum] and [onGoToArtist] follow the same rule.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    onEqualizer: () -> Unit,
    onSleepTimer: () -> Unit,
    onAddToPlaylist: (() -> Unit)?,
    onEditTags: (() -> Unit)?,
    onGoToAlbum: (() -> Unit)?,
    onGoToArtist: (() -> Unit)?,
    onShare: () -> Unit,
    showClearQueue: Boolean,
    onClearQueue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val scope = rememberCoroutineScope()
    // Removing the sheet at once would skip its exit animation: slide it out, then run the action.
    // Only the first tap counts: a second one during the slide would run its action too, or cancel the first.
    // The action removes the sheet, so the flag is never reset.
    var hiding by remember { mutableStateOf(false) }
    fun hideThen(action: () -> Unit): () -> Unit = {
        if (!hiding) {
            hiding = true
            scope.launch {
                sheetState.hide()
                action()
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SheetRow(R.drawable.ic_equalizer, R.string.sheet_equalizer, hideThen(onEqualizer))
        SheetRow(R.drawable.ic_timer, R.string.sheet_sleep_timer, hideThen(onSleepTimer))
        if (onAddToPlaylist != null) {
            SheetRow(R.drawable.ic_queue_music, R.string.add_to_playlist, hideThen(onAddToPlaylist))
        }
        if (onEditTags != null) SheetRow(R.drawable.ic_edit, R.string.edit_tags, hideThen(onEditTags))
        if (onGoToAlbum != null) SheetRow(R.drawable.ic_album, R.string.go_to_album, hideThen(onGoToAlbum))
        if (onGoToArtist != null) SheetRow(R.drawable.ic_person, R.string.go_to_artist, hideThen(onGoToArtist))
        SheetRow(R.drawable.ic_share, R.string.share, hideThen(onShare))
        if (showClearQueue) SheetRow(R.drawable.ic_playlist_remove, R.string.clear_user_queue, hideThen(onClearQueue))
    }
}
