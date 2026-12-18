package com.thelukez.unsalted.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

private const val ALBUM_SELECT = """
    SELECT albumId,
           MAX(album) AS album,
           MAX(albumKey) AS albumKey,
           MAX(albumArtist) AS albumArtist,
           MIN(artist) AS artist,
           COUNT(DISTINCT NULLIF(artistKey, '')) AS artistCount,
           MAX(year) AS year,
           COUNT(*) AS songCount,
           MAX(dateAddedSec) AS latestDateAddedSec
"""

private const val ALBUM_COLUMNS = "$ALBUM_SELECT FROM songs"

private const val ARTIST_COLUMNS = """
    SELECT artistKey,
           MAX(artist) AS artist,
           COUNT(DISTINCT albumId) AS albumCount,
           COUNT(*) AS songCount
    FROM songs
"""

private const val DELETE_CHUNK = 500

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY titleKey, id")
    fun observeSongs(): Flow<List<SongEntity>>

    @Query("$ALBUM_COLUMNS GROUP BY albumId ORDER BY MAX(albumKey) = '', MAX(albumKey), albumId")
    fun observeAlbums(): Flow<List<AlbumRow>>

    @Query("$ARTIST_COLUMNS GROUP BY artistKey ORDER BY artistKey = '', artistKey")
    fun observeArtists(): Flow<List<ArtistRow>>

    @Query("$ALBUM_COLUMNS WHERE albumId = :albumId GROUP BY albumId")
    fun observeAlbum(albumId: Long): Flow<AlbumRow?>

    @Query(
        """SELECT * FROM songs WHERE albumId = :albumId
           ORDER BY discNumber IS NULL, discNumber, trackNumber IS NULL, trackNumber, titleKey"""
    )
    fun observeAlbumSongs(albumId: Long): Flow<List<SongEntity>>

    @Query("$ARTIST_COLUMNS WHERE artistKey = :artistKey GROUP BY artistKey")
    fun observeArtist(artistKey: String): Flow<ArtistRow?>

    @Query(
        """$ALBUM_COLUMNS WHERE albumId IN (SELECT albumId FROM songs WHERE artistKey = :artistKey)
           GROUP BY albumId ORDER BY year IS NULL, year, MAX(albumKey)"""
    )
    fun observeArtistAlbums(artistKey: String): Flow<List<AlbumRow>>

    @Query("SELECT * FROM songs WHERE artistKey = :artistKey ORDER BY titleKey")
    fun observeArtistSongs(artistKey: String): Flow<List<SongEntity>>

    /**
     * Songs whose title, artist or album key contains [escapedWord]. [escapedWord] must already be escaped
     * with [escapeLike]. A prefilter: the caller still checks the other words of the query.
     */
    @Query(
        """SELECT * FROM songs
           WHERE (titleKey || ' ' || artistKey || ' ' || albumKey) LIKE '%' || :escapedWord || '%' ESCAPE '\'
           ORDER BY titleKey, id"""
    )
    fun searchSongs(escapedWord: String): Flow<List<SongEntity>>

    /** Albums whose own key or whose songs' artist keys contain [escapedWord] (see [searchSongs]). */
    @Query(
        """$ALBUM_SELECT, GROUP_CONCAT(DISTINCT artistKey) AS songArtistKeys
           FROM songs GROUP BY albumId
           HAVING MAX(albumKey) LIKE '%' || :escapedWord || '%' ESCAPE '\'
               OR GROUP_CONCAT(DISTINCT artistKey) LIKE '%' || :escapedWord || '%' ESCAPE '\'
           ORDER BY MAX(albumKey), albumId"""
    )
    fun searchAlbums(escapedWord: String): Flow<List<AlbumSearchRow>>

    /** Artists whose key contains [escapedWord] (see [searchSongs]). */
    @Query("$ARTIST_COLUMNS WHERE artistKey LIKE '%' || :escapedWord || '%' ESCAPE '\\' GROUP BY artistKey ORDER BY artistKey")
    fun searchArtists(escapedWord: String): Flow<List<ArtistRow>>

    /** The All songs summary without loading the library: its size and the first song's album in title order. */
    @Query(
        """SELECT COUNT(*) AS songCount,
                  (SELECT albumId FROM songs ORDER BY titleKey, id LIMIT 1) AS coverAlbumId
           FROM songs"""
    )
    fun observeLibrarySummary(): Flow<LibrarySummaryRow>

    @Query("SELECT COUNT(*) FROM songs")
    fun observeSongCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun songCount(): Int

    @Query("SELECT relativePath, COUNT(*) AS songCount FROM songs GROUP BY relativePath")
    fun observeFolderCounts(): Flow<List<FolderCountRow>>

    @Query("SELECT * FROM songs WHERE relativePath = :relativePath ORDER BY displayName COLLATE NOCASE")
    fun observeSongsInFolder(relativePath: String): Flow<List<SongEntity>>

    /** [escapedPrefix] must already be escaped with [escapeLike]. */
    @Query(
        """SELECT * FROM songs WHERE relativePath LIKE :escapedPrefix || '%' ESCAPE '\'
           ORDER BY relativePath, displayName COLLATE NOCASE"""
    )
    suspend fun songsUnderFolder(escapedPrefix: String): List<SongEntity>

    @Query("SELECT * FROM songs")
    suspend fun getAll(): List<SongEntity>

    /** Callers chunk [ids] at 500 to stay under SQLite's variable limit. */
    @Query("SELECT * FROM songs WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<SongEntity>

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun getById(id: Long): SongEntity?

    /** Display names of the songs directly in [relativePath], for checking a new file name against them. */
    @Query("SELECT displayName FROM songs WHERE relativePath = :relativePath")
    suspend fun displayNamesIn(relativePath: String): List<String>

    @Update
    suspend fun update(song: SongEntity)

    @Upsert
    suspend fun upsert(songs: List<SongEntity>)

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /** Upserts [upserts], then deletes [deleteIds] in chunks that stay under SQLite's variable limit. */
    @Transaction
    suspend fun applySync(upserts: List<SongEntity>, deleteIds: List<Long>) {
        if (upserts.isNotEmpty()) upsert(upserts)
        deleteIds.chunked(DELETE_CHUNK).forEach { deleteByIds(it) }
    }
}
