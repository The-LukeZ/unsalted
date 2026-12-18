package com.thelukez.unsalted.ui.library

import com.thelukez.unsalted.data.repository.CreateResult
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.domain.LibraryTab
import com.thelukez.unsalted.domain.LibraryTabOrder
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.sort.AlbumSortField
import com.thelukez.unsalted.domain.sort.ArtistSortField
import com.thelukez.unsalted.domain.sort.PlaylistSortField
import com.thelukez.unsalted.domain.sort.SongSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakeLibraryRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.testing.FakePlaylistRepository
import com.thelukez.unsalted.testing.InMemoryPreferencesDataStore
import com.thelukez.unsalted.testing.MainDispatcherRule
import com.thelukez.unsalted.testing.album
import com.thelukez.unsalted.testing.song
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

    @Test fun emptyLibraryKeepsPlaylistsTab() = runTest(main.dispatcher) {
        val playlists = FakePlaylistRepository().apply { create("Road trip") }
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository(), playlists = playlists)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state.showEmpty)
        assertFalse(state.showEmptyOn(LibraryTab.Playlists))
        assertTrue(state.showEmptyOn(LibraryTab.Albums))
        assertTrue(state.showEmptyOn(LibraryTab.Artists))
        assertTrue(state.showEmptyOn(LibraryTab.Folders))
    }

    @Test fun emptyLibraryWithoutPlaylistsEmptiesEveryTab() = runTest(main.dispatcher) {
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(LibraryTab.entries.all { vm.uiState.value.showEmptyOn(it) })
    }

    @Test fun exposesRepositoryLists() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1))
            foldersFlow[""] = MutableStateFlow(listOf(Folder("Music/", "Music", 1)))
        }
        val vm = viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.songCount)
        assertEquals("Music", vm.uiState.value.rootFolders.single().name)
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

    @Test fun libraryScreenDoesNotLoadTheWholeLibrary() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1, relativePath = "Music/"), song(2, relativePath = ""))
        }
        val vm = viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(2L), vm.uiState.value.rootSongs.map(Song::id))
        assertEquals(2, vm.uiState.value.songCount)
        assertEquals(0, repo.songsSubscriptions)
    }

    /** The Folders tab's root songs use the stored song sort, the one the All songs playlist sets. */
    @Test fun rootSongsFollowTheStoredSongSort() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(
                song(1, durationMs = 100, relativePath = ""),
                song(2, durationMs = 300, relativePath = ""),
                song(3, durationMs = 200, relativePath = ""),
            )
        }
        val settings = SettingsRepository(InMemoryPreferencesDataStore())
        settings.setSongSort(SortOrder(SongSortField.Duration, descending = true))
        val vm = viewModel(repo, FakePlayerConnection(), FakeFavoritesRepository(), settings)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L, 1L), vm.uiState.value.rootSongs.map(Song::id))
        settings.setSongSort(SortOrder(SongSortField.Duration))
        advanceUntilIdle()
        assertEquals(listOf(1L, 3L, 2L), vm.uiState.value.rootSongs.map(Song::id))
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

    @Test fun playlistsTabBuiltInsFirstThenSortedUsers() = runTest(main.dispatcher) {
        val playlists = FakePlaylistRepository()
        playlists.create("b")
        playlists.create("A")
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository(), playlists = playlists)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(
            listOf(
                PlaylistKey.AllSongs,
                PlaylistKey.Favorites,
                PlaylistKey.RecentlyAdded,
                PlaylistKey.MostPlayed,
                PlaylistKey.RecentlyPlayed,
            ),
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

    @Test fun tabOrderStartsWithTheDefaultAndFollowsTheStoredOrder() = runTest(main.dispatcher) {
        val settings = SettingsRepository(InMemoryPreferencesDataStore())
        val vm = viewModel(FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository(), settings)
        backgroundScope.launch { vm.tabOrder.collect {} }
        advanceUntilIdle()
        assertEquals(LibraryTabOrder.Default, vm.tabOrder.value)

        val order = listOf(LibraryTab.Artists, LibraryTab.Playlists, LibraryTab.Albums, LibraryTab.Folders)
        settings.setLibraryTabOrder(order)
        advanceUntilIdle()
        assertEquals(order, vm.tabOrder.value)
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
