package com.thelukez.lzmusic.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.FavoritesRepository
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
 * playing item (compare with [QueueEntry.index]). While shuffled the list is the shuffle order;
 * it can be reordered too.
 */
data class QueueUiState(
    val entries: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    val favoriteIds: Set<Long> = emptySet(),
)

private fun queueUiState(entries: List<QueueEntry>, state: PlayerState, favoriteIds: Set<Long>) = QueueUiState(
    entries = entries,
    currentIndex = state.currentIndex,
    favoriteIds = favoriteIds,
)

@HiltViewModel
class QueueViewModel @Inject constructor(
    private val conn: PlayerConnection,
    favorites: FavoritesRepository,
) : ViewModel() {

    // Eager, so `value` is always current: the screen reads it when it opens to scroll to the
    // playing item, however long the queue was closed. The combine is a cheap map.
    val uiState: StateFlow<QueueUiState> =
        combine(conn.queue, conn.state, favorites.favoriteIds, ::queueUiState)
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                queueUiState(conn.queue.value, conn.state.value, emptySet()),
            )

    fun play(entry: QueueEntry) = conn.playQueueIndex(entry.index)

    /** [fromPosition] and [toPosition] are list positions, not player indices. */
    fun move(fromPosition: Int, toPosition: Int) {
        val entries = conn.queue.value
        val from = entries.getOrNull(fromPosition) ?: return
        val to = entries.getOrNull(toPosition) ?: return
        if (from.index == to.index) return
        // Shuffled, the list is the shuffle order: moving there changes the order, not the item list.
        if (conn.state.value.playMode.shuffle) {
            conn.moveInPlayOrder(fromPosition, toPosition)
        } else {
            conn.moveQueueItem(from.index, to.index)
        }
    }

    fun remove(entry: QueueEntry) = conn.removeQueueItem(entry.index)
}
