package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.data.db.AlbumRow
import com.thelukez.unsalted.data.db.ArtistRow
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.data.db.SongEntity
import com.thelukez.unsalted.data.db.escapeLike
import com.thelukez.unsalted.data.mediastore.LibrarySyncer
import com.thelukez.unsalted.data.mediastore.MediaStoreWatcher
import com.thelukez.unsalted.di.ApplicationScope
import com.thelukez.unsalted.domain.FolderTree
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.FolderCount
import com.thelukez.unsalted.domain.model.SearchResults
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.search.matchRank
import com.thelukez.unsalted.domain.search.matchesAllWords
import com.thelukez.unsalted.domain.search.searchWords
import com.thelukez.unsalted.domain.search.sortedByRank
import com.thelukez.unsalted.domain.text.normalizeKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomLibraryRepository @Inject constructor(
    private val dao: SongDao,
    private val syncer: LibrarySyncer,
    private val watcher: MediaStoreWatcher,
    @ApplicationScope private val appScope: CoroutineScope,
) : LibraryRepository {
    override val songs: Flow<List<Song>> = dao.observeSongs().map { it.map(SongEntity::toSong) }
    override val songCount: Flow<Int> = dao.observeSongCount()
    override val albums: Flow<List<Album>> = dao.observeAlbums().map { it.map(AlbumRow::toAlbum) }
    override val artists: Flow<List<Artist>> = dao.observeArtists().map { it.map(ArtistRow::toArtist) }
    override val isSyncing: StateFlow<Boolean> = syncer.isSyncing

    override fun album(albumId: Long): Flow<Album?> = dao.observeAlbum(albumId).map { it?.toAlbum() }

    override fun albumSongs(albumId: Long): Flow<List<Song>> =
        dao.observeAlbumSongs(albumId).map { it.map(SongEntity::toSong) }

    override fun artist(artistKey: String): Flow<Artist?> = dao.observeArtist(artistKey).map { it?.toArtist() }

    override fun artistAlbums(artistKey: String): Flow<List<Album>> =
        dao.observeArtistAlbums(artistKey).map { it.map(AlbumRow::toAlbum) }

    override fun artistSongs(artistKey: String): Flow<List<Song>> =
        dao.observeArtistSongs(artistKey).map { it.map(SongEntity::toSong) }

    override fun folderChildren(path: String): Flow<List<Folder>> =
        dao.observeFolderCounts()
            .map { rows -> FolderTree.children(rows.map { FolderCount(it.relativePath, it.songCount) }, path) }
            .distinctUntilChanged()

    override fun folderSongs(path: String): Flow<List<Song>> =
        dao.observeSongsInFolder(path).map { it.map(SongEntity::toSong) }

    override suspend fun songsUnderFolder(path: String): List<Song> =
        dao.songsUnderFolder(escapeLike(path)).map(SongEntity::toSong)

    override suspend fun songsByIds(ids: List<Long>): List<Song> =
        ids.distinct().chunked(ID_CHUNK).flatMap { dao.getByIds(it) }.map(SongEntity::toSong)

    override fun search(query: String): Flow<SearchResults> {
        val words = searchWords(query)
        if (words.isEmpty()) return flowOf(SearchResults.Empty)
        // The longest word narrows the rows in SQL; every word is checked on the same text in Kotlin.
        val escaped = escapeLike(words.maxBy { it.length })
        val whole = words.joinToString(" ")
        return combine(
            dao.searchArtists(escaped),
            dao.searchAlbums(escaped),
            dao.searchSongs(escaped),
        ) { artists, albums, songs ->
            SearchResults(
                artists = artists
                    .filter { matchesAllWords(it.artistKey, words) }
                    .sortedByRank({ matchRank(it.artistKey, whole) }, compareBy { it.artistKey })
                    .map(ArtistRow::toArtist),
                albums = albums
                    .filter { matchesAllWords("${it.albumKey} ${it.songArtistKeys}", words) }
                    .sortedByRank({ matchRank(it.albumKey, whole) }, compareBy({ it.albumKey }, { it.albumId }))
                    .map { it.toAlbumRow().toAlbum() },
                songs = songs
                    .filter { matchesAllWords("${it.titleKey} ${it.artistKey} ${it.albumKey}", words) }
                    .sortedByRank({ matchRank(it.titleKey, whole) }, compareBy({ it.titleKey }, { it.id }))
                    .map(SongEntity::toSong),
            )
        }
    }

    override fun requestSync() {
        // Requested only after the audio permission is granted, so this is the point to start watching.
        watcher.start()
        appScope.launch { syncer.syncAll() }
    }

    override fun requestRescan() {
        appScope.launch { syncer.syncAll(full = true) }
    }
}

/** Stays under SQLite's variable limit in `IN (...)` queries. */
private const val ID_CHUNK = 500

internal fun SongEntity.toSong() = Song(
    id = id, title = title, titleKey = titleKey, artist = artist, album = album, albumKey = albumKey,
    albumArtist = albumArtist, albumId = albumId, artistKey = artistKey, durationMs = durationMs,
    trackNumber = trackNumber, discNumber = discNumber, year = year, genre = genre, relativePath = relativePath,
    displayName = displayName, mimeType = mimeType, dateAddedSec = dateAddedSec,
)

internal fun AlbumRow.toAlbum() = Album(
    id = albumId,
    title = album,
    titleKey = albumKey,
    artist = albumArtist ?: artist,
    artistKey = normalizeKey(albumArtist ?: artist ?: ""),
    isVariousArtists = albumArtist == null && artistCount > 1,
    year = year,
    songCount = songCount,
    latestDateAddedSec = latestDateAddedSec,
)

internal fun ArtistRow.toArtist() = Artist(key = artistKey, name = artist, albumCount = albumCount, songCount = songCount)
