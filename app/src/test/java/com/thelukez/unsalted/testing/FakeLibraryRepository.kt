package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.SearchResults
import com.thelukez.unsalted.domain.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** In-memory [LibraryRepository]. A key missing from a per-key map yields an empty list or `null`. */
class FakeLibraryRepository : LibraryRepository {
    var syncRequests: Int = 0
    var rescanRequests: Int = 0
    val syncing = MutableStateFlow(false)

    val songsFlow = MutableStateFlow<List<Song>>(emptyList())
    val albumsFlow = MutableStateFlow<List<Album>>(emptyList())
    val artistsFlow = MutableStateFlow<List<Artist>>(emptyList())

    /** Keyed by folder path; `""` is the root. */
    val foldersFlow = mutableMapOf<String, MutableStateFlow<List<Folder>>>()
    val folderSongsFlow = mutableMapOf<String, MutableStateFlow<List<Song>>>()
    val albumFlow = mutableMapOf<Long, MutableStateFlow<Album?>>()
    val albumSongsFlow = mutableMapOf<Long, MutableStateFlow<List<Song>>>()
    val artistFlow = mutableMapOf<String, MutableStateFlow<Artist?>>()
    val artistAlbumsFlow = mutableMapOf<String, MutableStateFlow<List<Album>>>()
    val artistSongsFlow = mutableMapOf<String, MutableStateFlow<List<Song>>>()

    /** Every query passed to [search], in order. */
    val searchCalls = mutableListOf<String>()

    /** What [search] returns for a query; tests replace it to control when results arrive. */
    var searchResults: (String) -> Flow<SearchResults> = { flowOf(SearchResults.Empty) }

    /** How many collectors [songs] has had; the Library screen should not need the whole list. */
    var songsSubscriptions: Int = 0

    override val songs: Flow<List<Song>> = songsFlow.onStart { songsSubscriptions++ }
    override val songCount: Flow<Int> = songsFlow.map { it.size }
    override val albums: Flow<List<Album>> = albumsFlow
    override val artists: Flow<List<Artist>> = artistsFlow
    override val isSyncing: StateFlow<Boolean> = syncing

    override fun album(albumId: Long): Flow<Album?> = albumFlow[albumId] ?: flowOf(null)
    override fun albumSongs(albumId: Long): Flow<List<Song>> = albumSongsFlow[albumId] ?: flowOf(emptyList())
    override fun artist(artistKey: String): Flow<Artist?> = artistFlow[artistKey] ?: flowOf(null)
    override fun artistAlbums(artistKey: String): Flow<List<Album>> = artistAlbumsFlow[artistKey] ?: flowOf(emptyList())
    override fun artistSongs(artistKey: String): Flow<List<Song>> = artistSongsFlow[artistKey] ?: flowOf(emptyList())
    override fun folderChildren(path: String): Flow<List<Folder>> = foldersFlow[path] ?: flowOf(emptyList())
    /** A path missing from [folderSongsFlow] yields the songs of [songsFlow] stored directly in it. */
    override fun folderSongs(path: String): Flow<List<Song>> =
        folderSongsFlow[path] ?: songsFlow.map { songs -> songs.filter { it.relativePath == path } }

    override fun search(query: String): Flow<SearchResults> {
        searchCalls += query
        return searchResults(query)
    }

    override suspend fun songsUnderFolder(path: String): List<Song> =
        songsFlow.value.filter { it.relativePath.startsWith(path) }

    override suspend fun songsByIds(ids: List<Long>): List<Song> {
        val wanted = ids.toSet()
        return songsFlow.value.filter { it.id in wanted }
    }

    override fun requestSync() {
        syncRequests++
    }

    override fun requestRescan() {
        rescanRequests++
    }
}
