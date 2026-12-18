package com.thelukez.unsalted.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

private const val CHUNK = 500

/** Counts and cover use visible entries only: the inner join with `songs` drops hidden ones. */
private const val SUMMARY_COLUMNS = """
    SELECT p.id AS id,
           p.name AS name,
           p.createdAtMs AS createdAtMs,
           COUNT(s.id) AS songCount,
           (SELECT s2.albumId
              FROM playlist_entries e2
              INNER JOIN songs s2 ON s2.id = e2.songId
              WHERE e2.playlistId = p.id
              ORDER BY e2.position
              LIMIT 1) AS coverAlbumId
    FROM playlists p
    LEFT JOIN playlist_entries e ON e.playlistId = p.id
    LEFT JOIN songs s ON s.id = e.songId
"""

@Dao
interface PlaylistDao {
    @Query("$SUMMARY_COLUMNS GROUP BY p.id ORDER BY p.name COLLATE NOCASE, p.id")
    fun observeSummaries(): Flow<List<PlaylistSummaryRow>>

    @Query("$SUMMARY_COLUMNS WHERE p.id = :playlistId GROUP BY p.id")
    fun observeSummary(playlistId: Long): Flow<PlaylistSummaryRow?>

    @Query(
        """SELECT s.* FROM playlist_entries e INNER JOIN songs s ON s.id = e.songId
           WHERE e.playlistId = :playlistId ORDER BY e.position"""
    )
    fun observeSongs(playlistId: Long): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY dateAddedSec DESC, id DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int): Flow<List<SongEntity>>

    @Query(
        """SELECT s.* FROM play_stats ps INNER JOIN songs s ON s.id = ps.songId
           WHERE ps.playCount > 0 ORDER BY ps.playCount DESC, ps.lastPlayedAtMs DESC LIMIT :limit"""
    )
    fun observeMostPlayed(limit: Int): Flow<List<SongEntity>>

    @Query(
        """SELECT s.* FROM play_stats ps INNER JOIN songs s ON s.id = ps.songId
           WHERE ps.lastPlayedAtMs > 0 ORDER BY ps.lastPlayedAtMs DESC LIMIT :limit"""
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<SongEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun get(playlistId: Long): PlaylistEntity?

    @Query("SELECT id, name FROM playlists ORDER BY name COLLATE NOCASE, id")
    suspend fun names(): List<PlaylistNameRow>

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAtMs = :nowMs WHERE id = :playlistId")
    suspend fun rename(playlistId: Long, name: String, nowMs: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun delete(playlistId: Long)

    @Query("SELECT songId FROM playlist_entries WHERE playlistId = :playlistId AND songId IN (:songIds)")
    suspend fun existingSongIds(playlistId: Long, songIds: List<Long>): List<Long>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntries(entries: List<PlaylistEntryEntity>)

    @Query("UPDATE playlists SET updatedAtMs = :nowMs WHERE id = :playlistId")
    suspend fun touch(playlistId: Long, nowMs: Long)

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId AND songId IN (:songIds)")
    suspend fun deleteEntries(playlistId: Long, songIds: List<Long>)

    @Query(
        """SELECT e.songId AS songId, e.position AS position
           FROM playlist_entries e INNER JOIN songs s ON s.id = e.songId
           WHERE e.playlistId = :playlistId ORDER BY e.position"""
    )
    suspend fun visibleEntries(playlistId: Long): List<PositionedEntry>

    @Query("UPDATE playlist_entries SET position = :position WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun setPosition(playlistId: Long, songId: Long, position: Int)

    /**
     * Appends the songs not yet in the playlist, in input order, and returns how many were new.
     * Repeats inside [songIds] count once. Bumps `updatedAtMs` when something was added.
     */
    @Transaction
    suspend fun addSongs(playlistId: Long, songIds: List<Long>, nowMs: Long): Int {
        val unique = songIds.distinct()
        val existing = unique.chunked(CHUNK).flatMap { existingSongIds(playlistId, it) }.toSet()
        val fresh = unique.filter { it !in existing }
        if (fresh.isEmpty()) return 0
        val start = maxPosition(playlistId) + 1
        insertEntries(fresh.mapIndexed { i, songId -> PlaylistEntryEntity(playlistId, songId, start + i, nowMs) })
        touch(playlistId, nowMs)
        return fresh.size
    }

    /** Inserts [playlist] and appends [songIds] in one transaction; returns the new playlist id. */
    @Transaction
    suspend fun insertWithSongs(playlist: PlaylistEntity, songIds: List<Long>): Long {
        val id = insert(playlist)
        if (songIds.isNotEmpty()) addSongs(id, songIds, playlist.createdAtMs)
        return id
    }

    suspend fun removeSongs(playlistId: Long, songIds: List<Long>) {
        songIds.chunked(CHUNK).forEach { deleteEntries(playlistId, it) }
    }

    /**
     * Moves the visible song at index [from] to index [to]. Hidden entries keep their slots, so a
     * song that returns to the library lands where it was.
     */
    @Transaction
    suspend fun moveVisible(playlistId: Long, from: Int, to: Int) {
        if (from == to) return
        val visible = visibleEntries(playlistId)
        if (from !in visible.indices || to !in visible.indices) return
        val moved = reassignPositions(visible, from, to)
        // Same index, same song and slot means unchanged; song ids and positions are unique, so this finds
        // exactly the rows `it !in visible` would, in linear time.
        moved.filterIndexed { i, entry -> entry != visible[i] }.forEach { setPosition(playlistId, it.songId, it.position) }
    }
}
