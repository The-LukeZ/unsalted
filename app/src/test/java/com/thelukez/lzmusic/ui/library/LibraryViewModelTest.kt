package com.thelukez.lzmusic.ui.library

import com.thelukez.lzmusic.data.repository.CreateResult
import com.thelukez.lzmusic.data.repository.SettingsRepository
import com.thelukez.lzmusic.domain.LibraryTab
import com.thelukez.lzmusic.domain.LibraryTabOrder
import com.thelukez.lzmusic.domain.PlaylistNameError
import com.thelukez.lzmusic.domain.model.Artist
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.PlaylistKey
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.sort.AlbumSortField
import com.thelukez.lzmusic.domain.sort.ArtistSortField
import com.thelukez.lzmusic.domain.sort.PlaylistSortField
import com.thelukez.lzmusic.domain.sort.SongSortField
import com.thelukez.lzmusic.domain.sort.SortOrder
import com.thelukez.lzmusic.testing.FakeFavoritesRepository
import com.thelukez.lzmusic.testing.FakeLibraryRepository
import com.thelukez.lzmusic.testing.FakePlayerConnection
import com.thelukez.lzmusic.testing.FakePlaylistRepository
import com.thelukez.lzmusic.testing.InMemoryPreferencesDataStore
import com.thelukez.lzmusic.testing.MainDispatcherRule
import com.thelukez.lzmusic.testing.album
import com.thelukez.lzmusic.testing.song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private fun viewModel(
        repo: FakeLibraryRepository,
        player: FakePlayerConnection,
        favorites: FakeFavoritesRepository,
        settings: SettingsRepository = SettingsRepository(InMemoryPreferencesDataStore()),
        playlists: FakePlaylistRepository = FakePlaylistRepository(),
    ) = LibraryViewModel(repo, player, favorites, playlists, settings, main.dispatcher)

    @Test fun requestsSyncOnceOnInit() {
        val repo = FakeLibraryRepository()
        viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
        assertEquals(1, repo.syncRequests)
    }

    @Test fun emptyStateHiddenWhileSyncing() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { syncing.value = true }
        val vm = viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showEmpty)
        repo.syncing.value = false
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showEmpty)
    }

    @Test fun exposesRepositoryLists() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1))
            foldersFlow[""] = MutableStateFlow(listOf(Folder("Music/", "Music", 1)))
        }
        val vm = viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.songs.size)
        assertEquals("Music", vm.uiState.value.rootFolders.single().name)
    }

    @Test fun tappingSongQueuesWholeList() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { songsFlow.value = listOf(song(1), song(2), song(3)) }
        val conn = FakePlayerConnection()
        val vm = viewModel(repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.playSong(song(2))
        assertEquals(listOf(1L, 2L, 3L) to 1, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun rootFolderSongQueuesOnlyRootSongs() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1, relativePath = "Music/"), song(2, relativePath = ""), song(3, relativePath = ""))
        }
        val conn = FakePlayerConnection()
        val vm = viewModel(repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.playRootFolderSong(song(3, relativePath = ""))
        assertEquals(listOf(2L, 3L) to 1, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun tappedSongIsFoundInTheListAsItIsWhenTheTapArrives() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { songsFlow.value = listOf(song(1), song(2), song(3)) }
        val conn = FakePlayerConnection()
        val vm = viewModel(repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val tapped = vm.uiState.value.songs[2]
        // A new song appears in front before the tap is handled: index 2 is now another song.
        repo.songsFlow.value = listOf(song(0), song(1), song(2), song(3))
        advanceUntilIdle()
        vm.playSong(tapped)
        assertEquals(listOf(0L, 1L, 2L, 3L) to 3, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun tappedRootSongIsFoundInTheListAsItIsWhenTheTapArrives() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1, relativePath = ""), song(2, relativePath = ""))
        }
        val conn = FakePlayerConnection()
        val vm = viewModel(repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val tapped = vm.uiState.value.rootSongs[1]
        repo.songsFlow.value = listOf(song(0, relativePath = ""), song(1, relativePath = ""), song(2, relativePath = ""))
        advanceUntilIdle()
        vm.playRootFolderSong(tapped)
        assertEquals(listOf(0L, 1L, 2L) to 2, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun tappingASongThatLeftTheListPlaysNothing() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { songsFlow.value = listOf(song(1), song(2)) }
        val conn = FakePlayerConnection()
        val vm = viewModel(repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val tapped = vm.uiState.value.songs[1]
        repo.songsFlow.value = listOf(song(1))
        advanceUntilIdle()
        vm.playSong(tapped)
        assertEquals(null, conn.lastPlay)
    }

    @Test fun addToQueueSendsSingleSong() {
        val conn = FakePlayerConnection()
        val vm = viewModel(FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.addToQueue(song(8))
        assertEquals(listOf(8L), conn.lastAddToQueue!!.map(Song::id))
    }

    @Test fun stateCarriesFavoritesAndUpdatesLive() = runTest(main.dispatcher) {
        val favorites = FakeFavoritesRepository(setOf(2L))
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), favorites)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(setOf(2L), vm.uiState.value.favoriteIds)
        favorites.toggle(5)
        advanceUntilIdle()
        assertEquals(setOf(2L, 5L), vm.uiState.value.favoriteIds)
        favorites.toggle(2)
        advanceUntilIdle()
        assertEquals(setOf(5L), vm.uiState.value.favoriteIds)
    }

    @Test fun songsFollowStoredSort() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1, durationMs = 100), song(2, durationMs = 300), song(3, durationMs = 200))
        }
        val settings = SettingsRepository(InMemoryPreferencesDataStore())
        settings.setSongSort(SortOrder(SongSortField.Duration, descending = true))
        val vm = viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository(), settings)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L, 1L), vm.uiState.value.songs.map(Song::id))
        assertEquals(SortOrder(SongSortField.Duration, descending = true), vm.uiState.value.songSort)
    }

    @Test fun changingSortReordersAndRemembersIt() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            albumsFlow.value = listOf(album(1, year = 2000), album(2, year = 1990), album(3, year = null))
            artistsFlow.value = listOf(Artist("a", "A", 1, 1), Artist("b", "B", 1, 5))
        }
        val settings = SettingsRepository(InMemoryPreferencesDataStore())
        val vm = viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository(), settings)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L, 3L), vm.uiState.value.albums.map { it.id })

        vm.setAlbumSort(SortOrder(AlbumSortField.Year))
        vm.setArtistSort(SortOrder(ArtistSortField.SongCount, descending = true))
        advanceUntilIdle()

        assertEquals(listOf(2L, 1L, 3L), vm.uiState.value.albums.map { it.id })
        assertEquals(listOf("b", "a"), vm.uiState.value.artists.map { it.key })
        assertEquals(SortOrder(AlbumSortField.Year), settings.albumSort.first())
    }

    @Test fun tappingSongQueuesTheSortedList() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1, durationMs = 100), song(2, durationMs = 300), song(3, durationMs = 200))
        }
        val conn = FakePlayerConnection()
        val vm = viewModel(repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        vm.setSongSort(SortOrder(SongSortField.Duration))
        advanceUntilIdle()
        vm.playSong(song(3))
        assertEquals(listOf(1L, 3L, 2L) to 1, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun playSongsStartsAtTheFirstSongInTheOrderGiven() {
        val conn = FakePlayerConnection()
        val vm = viewModel(FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.playSongs(listOf(song(3), song(1)))
        assertEquals(listOf(3L, 1L), conn.lastPlay!!.songs.map(Song::id))
        assertEquals(0, conn.lastPlay!!.startIndex)
    }

    @Test fun addToQueueSendsTheWholeListInOrder() {
        val conn = FakePlayerConnection()
        val vm = viewModel(FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.addToQueue(listOf(song(3), song(1)))
        assertEquals(listOf(3L, 1L), conn.lastAddToQueue!!.map(Song::id))
    }

    @Test fun emptyListsPlayAndQueueNothing() {
        val conn = FakePlayerConnection()
        val vm = viewModel(FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.playSongs(emptyList())
        vm.addToQueue(emptyList())
        assertEquals(null, conn.lastPlay)
        assertEquals(null, conn.lastAddToQueue)
    }

    @Test fun playlistsTabBuiltInsFirstThenSortedUsers() = runTest(main.dispatcher) {
        val playlists = FakePlaylistRepository()
        playlists.create("b")
        playlists.create("A")
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository(), playlists = playlists)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(
            listOf(PlaylistKey.Favorites, PlaylistKey.RecentlyAdded, PlaylistKey.MostPlayed, PlaylistKey.RecentlyPlayed),
            state.builtInPlaylists.map { it.key },
        )
        assertEquals(listOf("A", "b"), state.userPlaylists.map { it.name })
        assertEquals(SortOrder(PlaylistSortField.Name), state.playlistSort)
    }

    @Test fun playlistSortChangeReordersUsersAndIsRemembered() = runTest(main.dispatcher) {
        val playlists = FakePlaylistRepository()
        playlists.create("b")
        playlists.create("A")
        val settings = SettingsRepository(InMemoryPreferencesDataStore())
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository(), settings, playlists)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.setPlaylistSort(SortOrder(PlaylistSortField.DateCreated))
        advanceUntilIdle()
        assertEquals(listOf("A", "b"), vm.uiState.value.userPlaylists.map { it.name })
        assertEquals(SortOrder(PlaylistSortField.DateCreated, descending = true), settings.playlistSort.first())
        vm.setPlaylistSort(SortOrder(PlaylistSortField.DateCreated, descending = false))
        advanceUntilIdle()
        assertEquals(listOf("b", "A"), vm.uiState.value.userPlaylists.map { it.name })
        assertEquals(SortOrder(PlaylistSortField.DateCreated, descending = false), settings.playlistSort.first())
    }

    @Test fun tabOrderStartsWithTheDefaultAndRemembersChanges() = runTest(main.dispatcher) {
        val settings = SettingsRepository(InMemoryPreferencesDataStore())
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository(), settings)
        backgroundScope.launch { vm.tabOrder.collect {} }
        advanceUntilIdle()
        assertEquals(LibraryTabOrder.Default, vm.tabOrder.value)

        val order = listOf(LibraryTab.Artists, LibraryTab.Playlists, LibraryTab.Songs, LibraryTab.Albums, LibraryTab.Folders)
        vm.setTabOrder(order)
        advanceUntilIdle()
        assertEquals(order, vm.tabOrder.value)
        assertEquals(order, settings.libraryTabOrder.first())

        vm.setTabOrder(LibraryTabOrder.Default)
        advanceUntilIdle()
        assertEquals(LibraryTabOrder.Default, settings.libraryTabOrder.first())
    }

    @Test fun createPlaylistReportsTheResult() = runTest(main.dispatcher) {
        val playlists = FakePlaylistRepository()
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository(), playlists = playlists)
        backgroundScope.launch { vm.uiState.collect {} }
        assertTrue(vm.createPlaylist("Mix") is CreateResult.Created)
        assertEquals(CreateResult.Invalid(PlaylistNameError.Duplicate), vm.createPlaylist(" mix "))
        advanceUntilIdle()
        assertEquals(listOf("Mix"), vm.uiState.value.userPlaylists.map { it.name })
    }
}
