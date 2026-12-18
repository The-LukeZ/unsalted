package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.data.db.FavoriteDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomFavoritesRepository @Inject constructor(
    private val dao: FavoriteDao,
) : FavoritesRepository {
    override val favoriteIds: Flow<Set<Long>> = dao.observeIds().map { it.toSet() }

    override fun isFavorite(songId: Long): Flow<Boolean> = dao.observeIsFavorite(songId)

    override suspend fun toggle(songId: Long): Boolean = dao.toggle(songId, System.currentTimeMillis())
}
