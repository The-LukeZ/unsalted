package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.SearchResults
import com.thelukez.unsalted.domain.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The UI's read access to the library. Backed by Room only. */
interface LibraryRepository {
    val songs: Flow<List<Song>>

    /** How many songs the library holds, without loading them. */
    val songCount: Flow<Int>
    val albums: Flow<List<Album>>
    val artists: Flow<List<Artist>>
    val isSyncing: StateFlow<Boolean>

    fun album(albumId: Long): Flow<Album?>
    fun albumSongs(albumId: Long): Flow<List<Song>>
    fun artist(artistKey: String): Flow<Artist?>
    fun artistAlbums(artistKey: String): Flow<List<Album>>
    fun artistSongs(artistKey: String): Flow<List<Song>>

    /** Direct subfolders of [path] (`""` is the root), with song counts that include their subfolders. */
    fun folderChildren(path: String): Flow<List<Folder>>

    /** Songs directly inside [path]. */
    fun folderSongs(path: String): Flow<List<Song>>

    /** Songs inside [path] and all its subfolders. */
    suspend fun songsUnderFolder(path: String): List<Song>

    /** The songs with these [ids] that are in the library, in no particular order. */
    suspend fun songsByIds(ids: List<Long>): List<Song>

    /**
     * Artists, albums and songs matching every word of [query], each group ranked by how early the query
     * appears in the name, then in its default order. Words may match the title, artist or album. A query
     * without words gives [SearchResults.Empty].
     */
    fun search(query: String): Flow<SearchResults>

    /** Starts a full library sync in the app scope. Returns immediately. */
    fun requestSync()

    /** Starts a full rescan of MediaStore in the app scope, ignoring what the last sync recorded. Returns immediately. */
    fun requestRescan()
}
