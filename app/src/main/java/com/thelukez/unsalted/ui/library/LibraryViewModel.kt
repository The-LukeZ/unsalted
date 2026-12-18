package com.thelukez.unsalted.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.CreateResult
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.data.repository.PlaylistRepository
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.di.DefaultDispatcher
import com.thelukez.unsalted.domain.LibraryTab
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.model.indexOfSong
import com.thelukez.unsalted.domain.sort.AlbumSortField
import com.thelukez.unsalted.domain.sort.ArtistSortField
import com.thelukez.unsalted.domain.sort.PlaylistSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.domain.sort.applySort
import com.thelukez.unsalted.playback.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * [rootSongs] are the songs stored directly in the storage root, shown at the end of the Folders tab, in the
 * stored song sort (the All songs playlist's sort). [songCount] is the size of the whole library.
 */
data class LibraryUiState(
    val rootSongs: List<Song> = emptyList(),
    val songCount: Int = 0,
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val rootFolders: List<Folder> = emptyList(),
    val isLoaded: Boolean = false,
    val isSyncing: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
    val albumSort: SortOrder<AlbumSortField> = SortOrder(AlbumSortField.Title),
    val artistSort: SortOrder<ArtistSortField> = SortOrder(ArtistSortField.Name),
    /** All songs, Favorites, Recently added, Most played, Recently played, in that order. */
    val builtInPlaylists: List<PlaylistSummary> = emptyList(),
    /** Sorted by [playlistSort]. */
    val userPlaylists: List<PlaylistSummary> = emptyList(),
    val playlistSort: SortOrder<PlaylistSortField> = SortOrder(PlaylistSortField.Name),
) {
    val showEmpty: Boolean get() = isLoaded && !isSyncing && songCount == 0

    /** Whether [tab] shows the empty-library message: every tab does, except Playlists once the user has made one. */
    fun showEmptyOn(tab: LibraryTab): Boolean =
        showEmpty && !(tab == LibraryTab.Playlists && userPlaylists.isNotEmpty())
}

private data class PlaylistLists(
    val builtIns: List<PlaylistSummary>,
    val users: List<PlaylistSummary>,
    val sort: SortOrder<PlaylistSortField>,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    repo: LibraryRepository,
    private val player: PlayerConnection,
    favorites: FavoritesRepository,
    private val playlists: PlaylistRepository,
    private val settings: SettingsRepository,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    init {
        repo.requestSync()
    }

    // Only the root folder's songs are loaded, not the whole library. They use the song sort that the
    // All songs playlist sets.
    private val rootSongs = combine(repo.folderSongs(""), settings.songSort) { list, order -> list.applySort(order) }
        .flowOn(defaultDispatcher)
    private val albums = combine(repo.albums, settings.albumSort) { list, order -> list.applySort(order) to order }
        .flowOn(defaultDispatcher)
    private val artists = combine(repo.artists, settings.artistSort) { list, order -> list.applySort(order) to order }
        .flowOn(defaultDispatcher)

    private val userPlaylists = combine(playlists.userPlaylists, settings.playlistSort) { list, order -> list.applySort(order) to order }
        .flowOn(defaultDispatcher)

    private val lists = combine(
        rootSongs,
        repo.songCount,
        albums,
        artists,
        repo.folderChildren(""),
    ) { rootSongs, songCount, albums, artists, rootFolders ->
        LibraryUiState(
            rootSongs = rootSongs,
            songCount = songCount,
            albums = albums.first,
            artists = artists.first,
            rootFolders = rootFolders,
            isLoaded = true,
            albumSort = albums.second,
            artistSort = artists.second,
        )
    }

    private val playlistLists = combine(playlists.builtIns, userPlaylists) { builtIns, users ->
        PlaylistLists(builtIns, users.first, users.second)
    }

    val uiState: StateFlow<LibraryUiState> =
        combine(lists, repo.isSyncing, favorites.favoriteIds, playlistLists) { state, syncing, favoriteIds, playlistState ->
            state.copy(
                isSyncing = syncing,
                favoriteIds = favoriteIds,
                builtInPlaylists = playlistState.builtIns,
                userPlaylists = playlistState.users,
                playlistSort = playlistState.sort,
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    /**
     * Queues the songs in the storage root and starts at [song]. The list can change between the tap and
     * here, so the index is resolved now, not when the row was drawn.
     */
    fun playRootFolderSong(song: Song) {
        val songs = uiState.value.rootSongs
        val index = songs.indexOfSong(song)
        if (index >= 0) player.playSongs(songs, index)
    }

    fun addToQueue(song: Song) = player.addToQueue(listOf(song))

    fun setAlbumSort(order: SortOrder<AlbumSortField>) {
        viewModelScope.launch { settings.setAlbumSort(order) }
    }

    fun setArtistSort(order: SortOrder<ArtistSortField>) {
        viewModelScope.launch { settings.setArtistSort(order) }
    }

    fun setPlaylistSort(order: SortOrder<PlaylistSortField>) {
        viewModelScope.launch { settings.setPlaylistSort(order) }
    }

    /** The tabs in the user's order; null until the stored order has been read. */
    val tabOrder: StateFlow<List<LibraryTab>?> = settings.libraryTabOrder
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun createPlaylist(name: String): CreateResult = playlists.create(name)
}
