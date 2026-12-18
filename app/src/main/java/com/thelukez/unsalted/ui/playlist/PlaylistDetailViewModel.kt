package com.thelukez.unsalted.ui.playlist

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.PlaylistRepository
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.di.DefaultDispatcher
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.model.canRemove
import com.thelukez.unsalted.domain.model.canReorder
import com.thelukez.unsalted.domain.model.indexOfSong
import com.thelukez.unsalted.domain.sort.SongSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.domain.sort.applySort
import com.thelukez.unsalted.playback.PlayerConnection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [summary] is null until the playlist has loaded; a user playlist that no longer exists stays null and
 * [PlaylistDetailViewModel.closed] fires. [existingNames] are the user playlists' names (id to name), for the
 * rename dialog. [sort] is the song sort for All songs, which the user can change; other playlists keep
 * their own order and have none.
 */
data class PlaylistDetailUiState(
    val summary: PlaylistSummary? = null,
    val songs: List<Song> = emptyList(),
    val totalDurationMs: Long = 0,
    val canRemove: Boolean = false,
    val canReorder: Boolean = false,
    val isUser: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
    val existingNames: Map<Long, String> = emptyMap(),
    val sort: SortOrder<SongSortField>? = null,
)

@HiltViewModel(assistedFactory = PlaylistDetailViewModel.Factory::class)
class PlaylistDetailViewModel @AssistedInject constructor(
    @Assisted private val key: PlaylistKey,
    private val repo: PlaylistRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
    private val settings: SettingsRepository,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val userKey = key as? PlaylistKey.User

    private val initial = PlaylistDetailUiState(
        canRemove = key.canRemove,
        canReorder = key.canReorder,
        isUser = userKey != null,
    )

    /** All songs follows the stored song sort (the former Songs tab's); every other playlist keeps its order. */
    private val sortedSongs: Flow<Pair<List<Song>, SortOrder<SongSortField>?>> =
        if (key == PlaylistKey.AllSongs) {
            combine(repo.songs(key), settings.songSort) { songs, order -> songs.applySort(order) to order }
                .flowOn(defaultDispatcher)
        } else {
            repo.songs(key).map { it to null }
        }

    /**
     * The order the user just dragged to, shown until Room's list has caught up with it (so a second drag before
     * the first is saved starts from the list the user sees). Cleared when Room emits it, when the save fails, and
     * when all saves are done and Room shows something else. Set and read on the main thread.
     */
    private val pendingOrder = MutableStateFlow<List<Long>?>(null)
    private var movesInFlight = 0

    /** Bumped when a save fails: moves made before that were based on an order that was never saved, so they are skipped. */
    private var moveGeneration = 0
    private val moveLock = Mutex()

    val uiState: StateFlow<PlaylistDetailUiState> = combine(
        repo.summary(key),
        sortedSongs,
        favorites.favoriteIds,
        repo.userPlaylists.map { list -> list.mapNotNull { p -> (p.key as? PlaylistKey.User)?.let { it.id to p.name.orEmpty() } }.toMap() },
        pendingOrder,
    ) { summary, (stored, sort), favoriteIds, names, pending ->
        val songs = withPendingOrder(stored, pending)
        initial.copy(
            summary = summary,
            songs = songs,
            totalDurationMs = songs.sumOf { it.durationMs },
            favoriteIds = favoriteIds,
            existingNames = if (userKey != null) names else emptyMap(),
            sort = sort,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** The stored [stored] list, or the [pending] order of the same songs while it is still being saved. */
    private fun withPendingOrder(stored: List<Song>, pending: List<Long>?): List<Song> {
        if (pending == null) return stored
        val storedIds = stored.map { it.id }
        val settled = storedIds == pending || movesInFlight == 0 || storedIds.toSet() != pending.toSet()
        if (settled) {
            pendingOrder.compareAndSet(pending, null)
            return stored
        }
        val byId = stored.associateBy { it.id }
        return pending.map { byId.getValue(it) }
    }

    private val closedEvents = Channel<Unit>(Channel.CONFLATED)
    private val moveFailedEvents = Channel<Unit>(Channel.CONFLATED)
    private var isClosed = false

    /** Fires once when the screen should close: after [delete], or when a user playlist is gone. */
    val closed: Flow<Unit> = closedEvents.receiveAsFlow()

    init {
        if (userKey != null) {
            viewModelScope.launch {
                repo.summary(key).first { it == null }
                signalClosed()
            }
        }
    }

    private fun signalClosed() {
        if (isClosed) return
        isClosed = true
        closedEvents.trySend(Unit)
    }

    /** Queues the whole playlist and starts at [song]; does nothing when the song left the playlist meanwhile. */
    fun playSong(song: Song) {
        val songs = uiState.value.songs
        val index = songs.indexOfSong(song)
        if (index >= 0) player.playSongs(songs, index)
    }

    fun play() = player.playSongs(uiState.value.songs, 0)

    fun shuffle() = player.shuffleSongs(uiState.value.songs)

    /** Plays [songs] from the first one, in the order given. */
    fun playSongs(songs: List<Song>) {
        if (songs.isNotEmpty()) player.playSongs(songs, 0)
    }

    fun addToQueue(songs: List<Song>) {
        if (songs.isNotEmpty()) player.addToQueue(songs)
    }

    /** Removes the songs from a user playlist; on Favorites it removes the hearts. Does nothing on automatic playlists. */
    fun remove(songIds: List<Long>) {
        if (!key.canRemove || songIds.isEmpty()) return
        viewModelScope.launch { repo.remove(key, songIds) }
    }

    /** Stores the song sort; only All songs has one. It is the same sort the Folders tab uses for its root songs. */
    fun setSort(order: SortOrder<SongSortField>) {
        if (key != PlaylistKey.AllSongs) return
        viewModelScope.launch { settings.setSongSort(order) }
    }

    /** Fires when a reorder could not be saved; the list is back to the saved order then. */
    val moveFailed: Flow<Unit> = moveFailedEvents.receiveAsFlow()

    /**
     * Moves the song at visible index [from] to [to]; the new order shows at once and is saved in the order the
     * moves were made. Only user playlists have an order.
     */
    fun move(from: Int, to: Int) {
        val user = userKey ?: return
        val shown = pendingOrder.value ?: uiState.value.songs.map { it.id }
        if (from == to || from !in shown.indices || to !in shown.indices) return
        pendingOrder.value = shown.toMutableList().apply { add(to, removeAt(from)) }
        movesInFlight++
        val generation = moveGeneration
        viewModelScope.launch {
            try {
                moveLock.withLock {
                    // An earlier save failed meanwhile; these indices are for a list that was never saved.
                    if (generation != moveGeneration) return@withLock
                    try {
                        repo.move(user, from, to)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Still holding the lock: the generation must change before the next queued move can run,
                        // because releasing the lock can resume that move at once, on this thread.
                        moveGeneration++
                        Log.w(TAG, "Could not save the new order of playlist ${user.id}", e)
                        pendingOrder.value = null
                        moveFailedEvents.trySend(Unit)
                    }
                }
            } finally {
                movesInFlight--
            }
        }
    }

    /** Returns null when renamed, the reason otherwise. Does nothing on built-in playlists. */
    suspend fun rename(name: String): PlaylistNameError? = userKey?.let { repo.rename(it.id, name) }

    fun delete() {
        val user = userKey ?: return
        viewModelScope.launch {
            repo.delete(user.id)
            signalClosed()
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(key: PlaylistKey): PlaylistDetailViewModel
    }

    private companion object {
        const val TAG = "PlaylistDetail"
    }
}
