package com.thelukez.lzmusic.testing

import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.SearchResults
import com.thelukez.lzmusic.domain.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** In-memory [LibraryRepository]. A key missing from a per-key map yields an empty list or `null`. */
class FakeLibraryRepository : LibraryRepository {
    var syncRequests: Int = 0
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

    override val songs: Flow<List<Song>> = songsFlow
    override val albums: Flow<List<Album>> = albumsFlow
    override val artists: Flow<List<Artist>> = artistsFlow
    override val isSyncing: StateFlow<Boolean> = syncing

    override fun album(albumId: Long): Flow<Album?> = albumFlow[albumId] ?: flowOf(null)
    override fun albumSongs(albumId: Long): Flow<List<Song>> = albumSongsFlow[albumId] ?: flowOf(emptyList())
    override fun artist(artistKey: String): Flow<Artist?> = artistFlow[artistKey] ?: flowOf(null)
    override fun artistAlbums(artistKey: String): Flow<List<Album>> = artistAlbumsFlow[artistKey] ?: flowOf(emptyList())
    override fun artistSongs(artistKey: String): Flow<List<Song>> = artistSongsFlow[artistKey] ?: flowOf(emptyList())
    override fun folderChildren(path: String): Flow<List<Folder>> = foldersFlow[path] ?: flowOf(emptyList())
    override fun folderSongs(path: String): Flow<List<Song>> = folderSongsFlow[path] ?: flowOf(emptyList())

    override fun search(query: String): Flow<SearchResults> {
        searchCalls += query
        return searchResults(query)
    }

    override suspend fun songsUnderFolder(path: String): List<Song> =
        songsFlow.value.filter { it.relativePath.startsWith(path) }

    override fun requestSync() {
        syncRequests++
    }
}
