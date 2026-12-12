package com.thelukez.lzmusic.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import com.thelukez.lzmusic.data.repository.CreateResult
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.data.repository.PlaylistRepository
import com.thelukez.lzmusic.data.repository.SettingsRepository
import com.thelukez.lzmusic.di.DefaultDispatcher
import com.thelukez.lzmusic.domain.LibraryTab
import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.PlaylistSummary
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.model.indexOfSong
import com.thelukez.lzmusic.domain.sort.AlbumSortField
import com.thelukez.lzmusic.domain.sort.ArtistSortField
import com.thelukez.lzmusic.domain.sort.PlaylistSortField
import com.thelukez.lzmusic.domain.sort.SongSortField
import com.thelukez.lzmusic.domain.sort.SortOrder
import com.thelukez.lzmusic.domain.sort.applySort
import com.thelukez.lzmusic.playback.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val rootFolders: List<Folder> = emptyList(),
    val isLoaded: Boolean = false,
    val isSyncing: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
    val songSort: SortOrder<SongSortField> = SortOrder(SongSortField.Title),
    val albumSort: SortOrder<AlbumSortField> = SortOrder(AlbumSortField.Title),
    val artistSort: SortOrder<ArtistSortField> = SortOrder(ArtistSortField.Name),
    /** Favorites, Recently added, Most played, Recently played, in that order. */
    val builtInPlaylists: List<PlaylistSummary> = emptyList(),
    /** Sorted by [playlistSort]. */
    val userPlaylists: List<PlaylistSummary> = emptyList(),
    val playlistSort: SortOrder<PlaylistSortField> = SortOrder(PlaylistSortField.Name),
) {
    val showEmpty: Boolean get() = isLoaded && !isSyncing && songs.isEmpty()

    /** Songs stored directly in the storage root, shown at the end of the Folders tab. */
    val rootSongs: List<Song> = songs.filter { it.relativePath == "" }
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

    private val songs = combine(repo.songs, settings.songSort) { list, order -> list.applySort(order) to order }
        .flowOn(defaultDispatcher)
    private val albums = combine(repo.albums, settings.albumSort) { list, order -> list.applySort(order) to order }
        .flowOn(defaultDispatcher)
    private val artists = combine(repo.artists, settings.artistSort) { list, order -> list.applySort(order) to order }
        .flowOn(defaultDispatcher)

    private val userPlaylists = combine(playlists.userPlaylists, settings.playlistSort) { list, order -> list.applySort(order) to order }
        .flowOn(defaultDispatcher)

    private val lists = combine(songs, albums, artists, repo.folderChildren("")) { songs, albums, artists, rootFolders ->
        LibraryUiState(
            songs = songs.first,
            albums = albums.first,
            artists = artists.first,
            rootFolders = rootFolders,
            isLoaded = true,
            songSort = songs.second,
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

    /** Queues the whole Songs list and starts at [song]; does nothing when the song left the list meanwhile. */
    fun playSong(song: Song) = playFrom(uiState.value.songs, song)

    /** Queues the songs in the storage root and starts at [song]. */
    fun playRootFolderSong(song: Song) = playFrom(uiState.value.rootSongs, song)

    /** The list can change between the tap and here, so the index is resolved now, not when the row was drawn. */
    private fun playFrom(songs: List<Song>, song: Song) {
        val index = songs.indexOfSong(song)
        if (index >= 0) player.playSongs(songs, index)
    }

    fun addToQueue(song: Song) = player.addToQueue(listOf(song))

    /** Queues [songs] in the order given. */
    fun addToQueue(songs: List<Song>) {
        if (songs.isNotEmpty()) player.addToQueue(songs)
    }

    /** Plays [songs] from the first one, in the order given. */
    fun playSongs(songs: List<Song>) {
        if (songs.isNotEmpty()) player.playSongs(songs, 0)
    }

    fun setSongSort(order: SortOrder<SongSortField>) {
        viewModelScope.launch { settings.setSongSort(order) }
    }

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

    fun setTabOrder(order: List<LibraryTab>) {
        viewModelScope.launch { settings.setLibraryTabOrder(order) }
    }

    suspend fun createPlaylist(name: String): CreateResult = playlists.create(name)
}
