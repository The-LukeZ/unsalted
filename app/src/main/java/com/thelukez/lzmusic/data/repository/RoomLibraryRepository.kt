package com.thelukez.lzmusic.data.repository

import com.thelukez.lzmusic.data.db.AlbumRow
import com.thelukez.lzmusic.data.db.ArtistRow
import com.thelukez.lzmusic.data.db.SongDao
import com.thelukez.lzmusic.data.db.SongEntity
import com.thelukez.lzmusic.data.db.escapeLike
import com.thelukez.lzmusic.data.mediastore.LibrarySyncer
import com.thelukez.lzmusic.data.mediastore.MediaStoreWatcher
import com.thelukez.lzmusic.di.ApplicationScope
import com.thelukez.lzmusic.domain.FolderTree
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.FolderCount
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.text.normalizeKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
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

    override fun requestSync() {
        // Requested only after the audio permission is granted, so this is the point to start watching.
        watcher.start()
        appScope.launch { syncer.syncAll() }
    }
}

internal fun SongEntity.toSong() = Song(
    id = id, title = title, titleKey = titleKey, artist = artist, album = album, albumKey = albumKey,
    albumArtist = albumArtist, albumId = albumId, artistKey = artistKey, durationMs = durationMs,
    trackNumber = trackNumber, discNumber = discNumber, year = year, genre = genre, relativePath = relativePath,
    displayName = displayName, dateAddedSec = dateAddedSec,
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
