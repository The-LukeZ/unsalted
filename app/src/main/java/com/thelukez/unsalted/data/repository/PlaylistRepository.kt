package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.domain.model.Song
import kotlinx.coroutines.flow.Flow

/** Songs that were added ([added]) and songs that were in the playlist already ([alreadyThere]). */
data class AddResult(val added: Int, val alreadyThere: Int)

sealed interface CreateResult {
    data class Created(val key: PlaylistKey.User) : CreateResult

    data class Invalid(val error: PlaylistNameError) : CreateResult
}

interface PlaylistRepository {
    /** AllSongs, Favorites, RecentlyAdded, MostPlayed, RecentlyPlayed, in that order. */
    val builtIns: Flow<List<PlaylistSummary>>

    /** In no particular order; the UI sorts. */
    val userPlaylists: Flow<List<PlaylistSummary>>

    fun summary(key: PlaylistKey): Flow<PlaylistSummary?>

    fun songs(key: PlaylistKey): Flow<List<Song>>

    /**
     * Creates a playlist holding [songIds] (repeats count once). The playlist and its songs are written in one
     * transaction, so a failure leaves no empty playlist behind. An invalid name writes nothing.
     */
    suspend fun create(name: String, songIds: List<Long> = emptyList()): CreateResult

    /** Returns null when the playlist was renamed. */
    suspend fun rename(id: Long, name: String): PlaylistNameError?

    suspend fun delete(id: Long)

    /** Favorites adds hearts. Throws [IllegalArgumentException] when `!key.canAdd` (AllSongs and automatic playlists). */
    suspend fun add(key: PlaylistKey, songIds: List<Long>): AddResult

    /** Favorites removes hearts. Throws [IllegalArgumentException] when `!key.canRemove` (AllSongs and automatic playlists). */
    suspend fun remove(key: PlaylistKey, songIds: List<Long>)

    /** Moves the song at visible index [from] to index [to]. */
    suspend fun move(key: PlaylistKey.User, from: Int, to: Int)
}
