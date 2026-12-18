package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.repository.FavoritesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory [FavoritesRepository]. */
class FakeFavoritesRepository(initial: Set<Long> = emptySet()) : FavoritesRepository {
    val ids = MutableStateFlow(initial)

    override val favoriteIds: Flow<Set<Long>> = ids

    override fun isFavorite(songId: Long): Flow<Boolean> = ids.map { songId in it }

    /** When set, [toggle] throws it instead of flipping the heart. */
    var failure: Exception? = null

    override suspend fun toggle(songId: Long): Boolean {
        failure?.let { throw it }
        val nowFavorite = songId !in ids.value
        ids.value = if (nowFavorite) ids.value + songId else ids.value - songId
        return nowFavorite
    }
}
