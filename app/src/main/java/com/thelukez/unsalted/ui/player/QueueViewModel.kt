package com.thelukez.unsalted.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.playback.PlayerConnection
import com.thelukez.unsalted.playback.PlayerState
import com.thelukez.unsalted.playback.QueueEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.abs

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
            conn.moveInPlayOrder(from.index, to.index)
        } else {
            conn.moveQueueItem(from.index, to.index)
        }
    }

    // Removals sent while the player's queue still shows the list they were made from, in the
    // indices of that list. Each one shifts the later items down by one in the player.
    private var removalBase: List<QueueEntry>? = null
    private val sentRemovals = mutableListOf<QueueEntry>()

    /**
     * Removes [entry]. Its [QueueEntry.index] was right when the row was drawn, but an earlier removal
     * may have moved the item since, so the item is found again by its song ID in the player's current
     * queue (the same index first, then the closest one), and removals the player has not reported yet
     * are subtracted from the index sent. An item that is gone, or was already removed, is ignored.
     */
    fun remove(entry: QueueEntry) {
        val queue = conn.queue.value
        if (queue != removalBase) {
            removalBase = queue
            sentRemovals.clear()
        }
        val candidates = queue.filter { it.item.songId == entry.item.songId && it !in sentRemovals }
        val target = candidates.firstOrNull { it.index == entry.index }
            ?: candidates.minByOrNull { abs(it.index - entry.index) }
            ?: return
        val shift = sentRemovals.count { it.index < target.index }
        sentRemovals += target
        conn.removeQueueItem(target.index - shift)
    }
}
