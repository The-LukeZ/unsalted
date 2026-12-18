package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.data.db.FavoriteDao
import com.thelukez.unsalted.data.db.PlaylistDao
import com.thelukez.unsalted.data.db.PlaylistEntity
import com.thelukez.unsalted.data.db.PlaylistSummaryRow
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.data.db.SongEntity
import com.thelukez.unsalted.domain.NameCheck
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.checkPlaylistName
import com.thelukez.unsalted.domain.model.AUTO_PLAYLIST_LIMIT
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.model.canAdd
import com.thelukez.unsalted.domain.model.canRemove
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomPlaylistRepository @Inject constructor(
    private val dao: PlaylistDao,
    private val favoriteDao: FavoriteDao,
    private val songDao: SongDao,
) : PlaylistRepository {
    /** Keeps "check the name, then write" atomic, so two quick creates cannot both pass the duplicate check. */
    private val nameLock = Mutex()

    override val builtIns: Flow<List<PlaylistSummary>> = combine(
        allSongsSummary(),
        songEntities(PlaylistKey.Favorites),
        songEntities(PlaylistKey.RecentlyAdded),
        songEntities(PlaylistKey.MostPlayed),
        songEntities(PlaylistKey.RecentlyPlayed),
    ) { all, favorites, added, mostPlayed, recentlyPlayed ->
        listOf(
            all,
            builtInSummary(PlaylistKey.Favorites, favorites),
            builtInSummary(PlaylistKey.RecentlyAdded, added),
            builtInSummary(PlaylistKey.MostPlayed, mostPlayed),
            builtInSummary(PlaylistKey.RecentlyPlayed, recentlyPlayed),
        )
    }

    override val userPlaylists: Flow<List<PlaylistSummary>> =
        dao.observeSummaries().map { rows -> rows.map(PlaylistSummaryRow::toSummary) }

    override fun summary(key: PlaylistKey): Flow<PlaylistSummary?> = when (key) {
        is PlaylistKey.User -> dao.observeSummary(key.id).map { it?.toSummary() }
        PlaylistKey.AllSongs -> allSongsSummary()
        else -> songEntities(key).map { builtInSummary(key, it) }
    }

    override fun songs(key: PlaylistKey): Flow<List<Song>> =
        songEntities(key).map { it.map(SongEntity::toSong) }

    override suspend fun create(name: String, songIds: List<Long>): CreateResult = nameLock.withLock {
        when (val check = checkPlaylistName(name, existingNames())) {
            is NameCheck.Invalid -> CreateResult.Invalid(check.error)
            is NameCheck.Ok -> {
                val now = System.currentTimeMillis()
                val id = dao.insertWithSongs(PlaylistEntity(name = check.name, createdAtMs = now, updatedAtMs = now), songIds)
                CreateResult.Created(PlaylistKey.User(id))
            }
        }
    }

    override suspend fun rename(id: Long, name: String): PlaylistNameError? = nameLock.withLock {
        when (val check = checkPlaylistName(name, existingNames(), exceptId = id)) {
            is NameCheck.Invalid -> check.error
            is NameCheck.Ok -> {
                dao.rename(id, check.name, System.currentTimeMillis())
                null
            }
        }
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun add(key: PlaylistKey, songIds: List<Long>): AddResult {
        require(key.canAdd) { "Cannot add songs to $key" }
        val now = System.currentTimeMillis()
        val added = when (key) {
            is PlaylistKey.User -> dao.addSongs(key.id, songIds, now)
            else -> favoriteDao.addAll(songIds, now)
        }
        return AddResult(added = added, alreadyThere = songIds.distinct().size - added)
    }

    override suspend fun remove(key: PlaylistKey, songIds: List<Long>) {
        require(key.canRemove) { "Cannot remove songs from $key" }
        when (key) {
            is PlaylistKey.User -> dao.removeSongs(key.id, songIds)
            else -> favoriteDao.deleteAll(songIds)
        }
    }

    override suspend fun move(key: PlaylistKey.User, from: Int, to: Int) = dao.moveVisible(key.id, from, to)

    private suspend fun existingNames(): Map<Long, String> = dao.names().associate { it.id to it.name }

    /** Count and cover from one small query, so the library list is not loaded just for the Playlists tab. */
    private fun allSongsSummary(): Flow<PlaylistSummary> = songDao.observeLibrarySummary().map {
        PlaylistSummary(
            key = PlaylistKey.AllSongs, name = null, songCount = it.songCount, coverAlbumId = it.coverAlbumId, createdAtMs = 0,
        )
    }

    private fun songEntities(key: PlaylistKey): Flow<List<SongEntity>> = when (key) {
        is PlaylistKey.User -> dao.observeSongs(key.id)
        // The library itself, in title order; the detail screen applies the stored song sort.
        PlaylistKey.AllSongs -> songDao.observeSongs()
        PlaylistKey.Favorites -> favoriteDao.observeFavoriteSongs()
        PlaylistKey.RecentlyAdded -> dao.observeRecentlyAdded(AUTO_PLAYLIST_LIMIT)
        PlaylistKey.MostPlayed -> dao.observeMostPlayed(AUTO_PLAYLIST_LIMIT)
        PlaylistKey.RecentlyPlayed -> dao.observeRecentlyPlayed(AUTO_PLAYLIST_LIMIT)
    }
}

private fun builtInSummary(key: PlaylistKey, songs: List<SongEntity>) = PlaylistSummary(
    key = key, name = null, songCount = songs.size, coverAlbumId = songs.firstOrNull()?.albumId, createdAtMs = 0,
)

private fun PlaylistSummaryRow.toSummary() = PlaylistSummary(
    key = PlaylistKey.User(id), name = name, songCount = songCount, coverAlbumId = coverAlbumId, createdAtMs = createdAtMs,
)
