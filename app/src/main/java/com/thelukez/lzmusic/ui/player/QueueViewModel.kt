package com.thelukez.lzmusic.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.playback.PlayerConnection
import com.thelukez.lzmusic.playback.PlayerState
import com.thelukez.lzmusic.playback.QueueEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * [entries] are in play order and keep played items. [currentIndex] is the player index of the
 * playing item (compare with [QueueEntry.index]). While shuffled the list is the shuffle order,
 * which cannot be reordered.
 */
data class QueueUiState(
    val entries: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    val canReorder: Boolean = true,
)

private fun queueUiState(entries: List<QueueEntry>, state: PlayerState) = QueueUiState(
    entries = entries,
    currentIndex = state.currentIndex,
    canReorder = !state.playMode.shuffle,
)

@HiltViewModel
class QueueViewModel @Inject constructor(
    private val conn: PlayerConnection,
) : ViewModel() {

    // Eager, so `value` is always current: the screen reads it when it opens to scroll to the
    // playing item, however long the queue was closed. The combine is a cheap map.
    val uiState: StateFlow<QueueUiState> =
        combine(conn.queue, conn.state, ::queueUiState)
            .stateIn(viewModelScope, SharingStarted.Eagerly, queueUiState(conn.queue.value, conn.state.value))

    fun play(entry: QueueEntry) = conn.playQueueIndex(entry.index)

    /** [fromPosition] and [toPosition] are list positions, not player indices. */
    fun move(fromPosition: Int, toPosition: Int) {
        if (conn.state.value.playMode.shuffle) return
        val entries = conn.queue.value
        val from = entries.getOrNull(fromPosition) ?: return
        val to = entries.getOrNull(toPosition) ?: return
        if (from.index == to.index) return
        conn.moveQueueItem(from.index, to.index)
    }

    fun remove(entry: QueueEntry) = conn.removeQueueItem(entry.index)
}
