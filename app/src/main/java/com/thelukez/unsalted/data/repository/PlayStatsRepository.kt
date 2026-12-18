package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.data.db.PlayStatsDao
import javax.inject.Inject
import javax.inject.Singleton

interface PlayStatsRepository {
    /** Counts one play of [songId], finished now. */
    suspend fun recordPlay(songId: Long)
}

@Singleton
class RoomPlayStatsRepository @Inject constructor(
    private val dao: PlayStatsDao,
) : PlayStatsRepository {
    override suspend fun recordPlay(songId: Long) = dao.recordPlay(songId, System.currentTimeMillis())
}
