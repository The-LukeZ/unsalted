package com.thelukez.unsalted.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

private const val CHUNK = 500

@Dao
interface FavoriteDao {
    @Query("SELECT songId FROM favorites ORDER BY addedAtMs, songId")
    fun observeIds(): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    fun observeIsFavorite(songId: Long): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    suspend fun isFavorite(songId: Long): Boolean

    /** Hearts whose song is not in the library are hidden, not removed. */
    @Query(
        """SELECT s.* FROM favorites f INNER JOIN songs s ON s.id = f.songId
           ORDER BY f.addedAtMs DESC, f.songId DESC"""
    )
    fun observeFavoriteSongs(): Flow<List<SongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(favorites: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun delete(songId: Long)

    @Query("DELETE FROM favorites WHERE songId IN (:songIds)")
    suspend fun deleteByIds(songIds: List<Long>)

    @Query("SELECT songId FROM favorites WHERE songId IN (:songIds)")
    suspend fun existingIds(songIds: List<Long>): List<Long>

    /** Hearts every song in [songIds] that is not a favorite yet and returns how many were new. */
    @Transaction
    suspend fun addAll(songIds: List<Long>, nowMs: Long): Int {
        val unique = songIds.distinct()
        val existing = unique.chunked(CHUNK).flatMap { existingIds(it) }.toSet()
        val fresh = unique.filter { it !in existing }
        insertAll(fresh.map { FavoriteEntity(it, nowMs) })
        return fresh.size
    }

    suspend fun deleteAll(songIds: List<Long>) {
        songIds.chunked(CHUNK).forEach { deleteByIds(it) }
    }

    /** Flips the heart for [songId] and returns the new state (`true` = now a favorite). */
    @Transaction
    suspend fun toggle(songId: Long, nowMs: Long): Boolean {
        if (isFavorite(songId)) {
            delete(songId)
            return false
        }
        insert(FavoriteEntity(songId, nowMs))
        return true
    }
}
