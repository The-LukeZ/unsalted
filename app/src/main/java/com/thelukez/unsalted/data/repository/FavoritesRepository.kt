package com.thelukez.unsalted.data.repository

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

interface FavoritesRepository {
    val favoriteIds: Flow<Set<Long>>

    fun isFavorite(songId: Long): Flow<Boolean>

    /** Flips the heart and returns the new state. */
    suspend fun toggle(songId: Long): Boolean
}

private const val TAG = "Favorites"

/**
 * [FavoritesRepository.toggle] for fire-and-forget callers (the heart button, the notification button): a
 * database failure is logged instead of crashing the app or the playback service. Cancellation still propagates.
 */
suspend fun FavoritesRepository.toggleOrLog(songId: Long) {
    try {
        toggle(songId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Could not toggle favorite for song $songId", e)
    }
}
