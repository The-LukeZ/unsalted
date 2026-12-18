package com.thelukez.unsalted.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction

@Dao
interface PlayStatsDao {
    @Query("SELECT * FROM play_stats WHERE songId = :songId")
    suspend fun get(songId: Long): PlayStatsEntity?

    @Query("INSERT OR IGNORE INTO play_stats (songId, playCount, lastPlayedAtMs) VALUES (:songId, 0, 0)")
    suspend fun ensureRow(songId: Long)

    @Query("UPDATE play_stats SET playCount = playCount + 1, lastPlayedAtMs = :nowMs WHERE songId = :songId")
    suspend fun increment(songId: Long, nowMs: Long)

    /** Counts one play of [songId] finished at [nowMs]. */
    @Transaction
    suspend fun recordPlay(songId: Long, nowMs: Long) {
        ensureRow(songId)
        increment(songId, nowMs)
    }
}
