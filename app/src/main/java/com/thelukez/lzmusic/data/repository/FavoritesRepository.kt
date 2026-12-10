package com.thelukez.lzmusic.data.repository

import kotlinx.coroutines.flow.Flow

interface FavoritesRepository {
    val favoriteIds: Flow<Set<Long>>

    fun isFavorite(songId: Long): Flow<Boolean>

    /** Flips the heart and returns the new state. */
    suspend fun toggle(songId: Long): Boolean
}
