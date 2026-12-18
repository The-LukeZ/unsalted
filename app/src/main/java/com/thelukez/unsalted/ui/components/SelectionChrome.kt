package com.thelukez.unsalted.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.ui.playlist.rememberAddToPlaylist

/**
 * A song list's multi-select wiring: the [selection], the bar that replaces the screen's top bar while songs are
 * selected, and the action bar. Every action gets the selected songs in list order. Play, add to queue and remove
 * clear the selection afterwards; add to playlist clears it once the songs were added; edit tags keeps it.
 */
@Stable
class SelectionChrome internal constructor(
    val selection: SongSelection,
    private val songs: State<List<Song>>,
    private val onPlay: State<(List<Song>) -> Unit>,
    private val onAddToQueue: State<(List<Song>) -> Unit>,
    private val addToPlaylist: State<(songIds: List<Long>) -> Unit>,
    private val onRemoveFromPlaylist: State<((List<Song>) -> Unit)?>,
    private val onEditTags: State<((List<Song>) -> Unit)?>,
) {
    private fun selected(): List<Song> = selectedInListOrder(songs.value, selection.ids)

    /** The selection bar while songs are selected, else [normal]. */
    @Composable
    fun TopBar(normal: @Composable () -> Unit) {
        if (selection.isActive) {
            val context = LocalContext.current
            SelectionTopBar(
                count = selection.ids.size,
                onSelectAll = {
                    if (selection.selectAll(songs.value)) {
                        val message = context.getString(R.string.selection_limit, SongSelection.MaxSelected)
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
                onClose = selection::clear,
            )
        } else {
            normal()
        }
    }

    /** The action bar while songs are selected; nothing otherwise. */
    @Composable
    fun BottomBar() {
        if (!selection.isActive) return
        val context = LocalContext.current
        val remove = onRemoveFromPlaylist.value
        val editTags = onEditTags.value
        SelectionActionBar(
            onPlay = {
                onPlay.value(selected())
                selection.clear()
            },
            onAddToQueue = {
                onAddToQueue.value(selected())
                Toast.makeText(context, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
                selection.clear()
            },
            onAddToPlaylist = { addToPlaylist.value(selected().map { it.id }) },
            onRemove = remove?.let {
                {
                    it(selected())
                    selection.clear()
                }
            },
            onEditTags = editTags?.let { { it(selected()) } },
        )
    }
}

/**
 * A [SelectionChrome] over [songs]: the selection survives rotation and drops songs that leave [songs], back ends
 * selection mode, and add to playlist opens the playlist picker. Remove and edit tags are offered only when their
 * callbacks are not null.
 */
@Composable
fun rememberSelectionChrome(
    songs: List<Song>,
    onPlay: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onRemoveFromPlaylist: ((List<Song>) -> Unit)? = null,
    onEditTags: ((List<Song>) -> Unit)? = null,
): SelectionChrome {
    val selection = rememberSongSelection(songs)
    val addToPlaylist = rememberAddToPlaylist(onAdded = selection::clear)
    BackHandler(selection.isActive) { selection.clear() }

    val currentSongs = rememberUpdatedState(songs)
    val currentOnPlay = rememberUpdatedState(onPlay)
    val currentOnAddToQueue = rememberUpdatedState(onAddToQueue)
    val currentAddToPlaylist = rememberUpdatedState(addToPlaylist)
    val currentOnRemove = rememberUpdatedState(onRemoveFromPlaylist)
    val currentOnEditTags = rememberUpdatedState(onEditTags)
    return remember(selection) {
        SelectionChrome(
            selection = selection,
            songs = currentSongs,
            onPlay = currentOnPlay,
            onAddToQueue = currentOnAddToQueue,
            addToPlaylist = currentAddToPlaylist,
            onRemoveFromPlaylist = currentOnRemove,
            onEditTags = currentOnEditTags,
        )
    }
}
