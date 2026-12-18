package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.repository.AddResult
import com.thelukez.unsalted.data.repository.CreateResult
import com.thelukez.unsalted.data.repository.PlaylistRepository
import com.thelukez.unsalted.domain.NameCheck
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.checkPlaylistName
import com.thelukez.unsalted.domain.model.AUTO_PLAYLIST_LIMIT
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.model.canAdd
import com.thelukez.unsalted.domain.model.canRemove
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory [PlaylistRepository]. Like the Room one, playlists and Favorites keep entries whose song is
 * not in [library] but hide them. Set [mostPlayedIds] and [recentlyPlayedIds] to fill those two playlists.
 */
class FakePlaylistRepository(
    val library: MutableStateFlow<List<Song>> = MutableStateFlow(emptyList()),
) : PlaylistRepository {
    /** Playlist id to name, in creation order. A playlist's `createdAtMs` is its id. */
    val names = MutableStateFlow<Map<Long, String>>(emptyMap())

    /** Playlist id to its song ids in order. */
    val entries = MutableStateFlow<Map<Long, List<Long>>>(emptyMap())

    /** Hearted song ids, newest first. */
    val favoriteIds = MutableStateFlow<List<Long>>(emptyList())

    val mostPlayedIds = MutableStateFlow<List<Long>>(emptyList())
    val recentlyPlayedIds = MutableStateFlow<List<Long>>(emptyList())

    /** When set, the next [move] throws it once, like a failed save. */
    var moveError: Exception? = null

    /** When set, [move] waits for it first, so a test can hold a save back while the list is reordered again. */
    var moveGate: CompletableDeferred<Unit>? = null

    private var nextId = 1L

    override val builtIns: Flow<List<PlaylistSummary>> = combine(
        songs(PlaylistKey.AllSongs),
        songs(PlaylistKey.Favorites),
        songs(PlaylistKey.RecentlyAdded),
        songs(PlaylistKey.MostPlayed),
        songs(PlaylistKey.RecentlyPlayed),
    ) { all, favorites, added, mostPlayed, recentlyPlayed ->
        listOf(
            builtInSummary(PlaylistKey.AllSongs, all),
            builtInSummary(PlaylistKey.Favorites, favorites),
            builtInSummary(PlaylistKey.RecentlyAdded, added),
            builtInSummary(PlaylistKey.MostPlayed, mostPlayed),
            builtInSummary(PlaylistKey.RecentlyPlayed, recentlyPlayed),
        )
    }

    override val userPlaylists: Flow<List<PlaylistSummary>> =
        combine(names, entries, library) { names, entries, library ->
            names.keys.map { userSummary(it, names, entries, library) }
        }

    override fun summary(key: PlaylistKey): Flow<PlaylistSummary?> = when (key) {
        is PlaylistKey.User -> combine(names, entries, library) { names, entries, library ->
            if (key.id in names) userSummary(key.id, names, entries, library) else null
        }
        else -> songs(key).map { builtInSummary(key, it) }
    }

    override fun songs(key: PlaylistKey): Flow<List<Song>> = when (key) {
        is PlaylistKey.User -> combine(entries, library) { entries, library -> visible(entries[key.id].orEmpty(), library) }
        PlaylistKey.AllSongs -> library
        PlaylistKey.Favorites -> combine(favoriteIds, library) { ids, library -> visible(ids, library) }
        PlaylistKey.RecentlyAdded -> library.map { songs ->
            songs.sortedWith(compareByDescending<Song> { it.dateAddedSec }.thenByDescending { it.id })
                .take(AUTO_PLAYLIST_LIMIT)
        }
        PlaylistKey.MostPlayed -> combine(mostPlayedIds, library) { ids, library -> visible(ids, library).take(AUTO_PLAYLIST_LIMIT) }
        PlaylistKey.RecentlyPlayed ->
            combine(recentlyPlayedIds, library) { ids, library -> visible(ids, library).take(AUTO_PLAYLIST_LIMIT) }
    }

    override suspend fun create(name: String, songIds: List<Long>): CreateResult =
        when (val check = checkPlaylistName(name, names.value)) {
            is NameCheck.Invalid -> CreateResult.Invalid(check.error)
            is NameCheck.Ok -> {
                val id = nextId++
                names.update { it + (id to check.name) }
                entries.update { it + (id to songIds.distinct()) }
                CreateResult.Created(PlaylistKey.User(id))
            }
        }

    override suspend fun rename(id: Long, name: String): PlaylistNameError? =
        when (val check = checkPlaylistName(name, names.value, exceptId = id)) {
            is NameCheck.Invalid -> check.error
            is NameCheck.Ok -> {
                names.update { if (id in it) it + (id to check.name) else it }
                null
            }
        }

    override suspend fun delete(id: Long) {
        names.update { it - id }
        entries.update { it - id }
    }

    override suspend fun add(key: PlaylistKey, songIds: List<Long>): AddResult {
        require(key.canAdd) { "Cannot add songs to $key" }
        val unique = songIds.distinct()
        val current = currentIds(key)
        val fresh = unique.filter { it !in current }
        when (key) {
            is PlaylistKey.User -> entries.update { it + (key.id to current + fresh) }
            else -> favoriteIds.update { fresh.reversed() + it }
        }
        return AddResult(added = fresh.size, alreadyThere = unique.size - fresh.size)
    }

    override suspend fun remove(key: PlaylistKey, songIds: List<Long>) {
        require(key.canRemove) { "Cannot remove songs from $key" }
        val gone = songIds.toSet()
        when (key) {
            is PlaylistKey.User -> entries.update { it + (key.id to it[key.id].orEmpty().filter { id -> id !in gone }) }
            else -> favoriteIds.update { it.filter { id -> id !in gone } }
        }
    }

    override suspend fun move(key: PlaylistKey.User, from: Int, to: Int) {
        moveGate?.await()
        moveError?.let {
            moveError = null
            throw it
        }
        val ids = entries.value[key.id].orEmpty()
        val inLibrary = library.value.map { it.id }.toSet()
        val visible = ids.filter { it in inLibrary }.toMutableList()
        if (from == to || from !in visible.indices || to !in visible.indices) return
        visible.add(to, visible.removeAt(from))
        // Hidden entries keep their slots, like in Room.
        val queue = visible.iterator()
        entries.update { it + (key.id to ids.map { id -> if (id in inLibrary) queue.next() else id }) }
    }

    private fun currentIds(key: PlaylistKey): List<Long> =
        if (key is PlaylistKey.User) entries.value[key.id].orEmpty() else favoriteIds.value

    private fun visible(ids: List<Long>, library: List<Song>): List<Song> {
        val byId = library.associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    private fun userSummary(
        id: Long,
        names: Map<Long, String>,
        entries: Map<Long, List<Long>>,
        library: List<Song>,
    ): PlaylistSummary {
        val songs = visible(entries[id].orEmpty(), library)
        return PlaylistSummary(PlaylistKey.User(id), names.getValue(id), songs.size, songs.firstOrNull()?.albumId, createdAtMs = id)
    }

    private fun builtInSummary(key: PlaylistKey, songs: List<Song>) =
        PlaylistSummary(key, name = null, songCount = songs.size, coverAlbumId = songs.firstOrNull()?.albumId, createdAtMs = 0)
}
