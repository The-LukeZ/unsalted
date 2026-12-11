package com.thelukez.lzmusic.ui.library

import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.testing.FakeFavoritesRepository
import com.thelukez.lzmusic.testing.FakeLibraryRepository
import com.thelukez.lzmusic.testing.FakePlayerConnection
import com.thelukez.lzmusic.testing.MainDispatcherRule
import com.thelukez.lzmusic.testing.song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

    @Test fun requestsSyncOnceOnInit() {
        val repo = FakeLibraryRepository()
        LibraryViewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
        assertEquals(1, repo.syncRequests)
    }

    @Test fun emptyStateHiddenWhileSyncing() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { syncing.value = true }
        val vm = LibraryViewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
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
        val vm = LibraryViewModel(repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.songs.size)
        assertEquals("Music", vm.uiState.value.rootFolders.single().name)
    }

    @Test fun tappingSongQueuesWholeList() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { songsFlow.value = listOf(song(1), song(2), song(3)) }
        val conn = FakePlayerConnection()
        val vm = LibraryViewModel(repo, conn, FakeFavoritesRepository())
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
        val vm = LibraryViewModel(repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.playRootFolderSong(song(3, relativePath = ""))
        assertEquals(listOf(2L, 3L) to 1, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun tappedSongIsFoundInTheListAsItIsWhenTheTapArrives() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { songsFlow.value = listOf(song(1), song(2), song(3)) }
        val conn = FakePlayerConnection()
        val vm = LibraryViewModel(repo, conn, FakeFavoritesRepository())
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
        val vm = LibraryViewModel(repo, conn, FakeFavoritesRepository())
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
        val vm = LibraryViewModel(repo, conn, FakeFavoritesRepository())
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
        val vm = LibraryViewModel(FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.addToQueue(song(8))
        assertEquals(listOf(8L), conn.lastAddToQueue!!.map(Song::id))
    }

    @Test fun stateCarriesFavoritesAndUpdatesLive() = runTest(main.dispatcher) {
        val favorites = FakeFavoritesRepository(setOf(2L))
        val vm = LibraryViewModel(FakeLibraryRepository(), FakePlayerConnection(), favorites)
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
}
