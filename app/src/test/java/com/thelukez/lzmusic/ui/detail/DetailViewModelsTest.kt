package com.thelukez.lzmusic.ui.detail

import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.text.normalizeKey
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    @Test fun albumDiscCountIgnoresNulls() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            albumSongsFlow[1] = MutableStateFlow(
                listOf(song(1, discNumber = 1), song(2, discNumber = 2), song(3, discNumber = null)),
            )
        }
        val vm = AlbumDetailViewModel(1, repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.discCount)
    }

    @Test fun missingAlbumIsLoadedButNull() = runTest(main.dispatcher) {
        val vm = AlbumDetailViewModel(99, FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLoaded)
        assertNull(vm.uiState.value.album)
    }

    @Test fun unknownArtistKeyLoadsSongs() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            artistSongsFlow[""] = MutableStateFlow(listOf(song(1, artist = null)))
        }
        val vm = ArtistDetailViewModel("", repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.songs.size)
    }

    @Test fun folderNameFromPath() {
        assertEquals("100%_Hits", FolderViewModel("Music/100%_Hits/", FakeLibraryRepository(), FakePlayerConnection(), FakeFavoritesRepository()).uiState.value.name)
    }

    @Test fun albumArtistKeyLinksWhenASongHasThatArtist() {
        val state = AlbumDetailUiState(
            album = Album(1, "A", "The Band", isVariousArtists = false, year = null, songCount = 1),
            songs = listOf(song(1, artist = "the band")),
            isLoaded = true,
        )
        assertEquals(normalizeKey("The Band"), state.artistKey)
    }

    @Test fun albumArtistKeyNullWhenNoSongHasThatArtist() {
        val state = AlbumDetailUiState(
            album = Album(1, "A", "Album Artist Tag", isVariousArtists = false, year = null, songCount = 1),
            songs = listOf(song(1, artist = "Someone Else")),
            isLoaded = true,
        )
        assertNull(state.artistKey)
    }

    @Test fun albumArtistKeyNullForVariousOrUnknown() {
        val various = Album(1, "A", null, isVariousArtists = true, year = null, songCount = 2)
        assertNull(AlbumDetailUiState(various, listOf(song(1, artist = null)), true).artistKey)
        val unknown = Album(1, "A", null, isVariousArtists = false, year = null, songCount = 1)
        assertNull(AlbumDetailUiState(unknown, listOf(song(1, artist = null)), true).artistKey)
    }

    @Test fun albumPlayQueuesWholeAlbumFromIndex() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { albumSongsFlow[1] = MutableStateFlow(listOf(song(1), song(2), song(3))) }
        val conn = FakePlayerConnection()
        val vm = AlbumDetailViewModel(1, repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.play(2)
        assertEquals(listOf(1L, 2L, 3L) to 2, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
        vm.play()
        assertEquals(0, conn.lastPlay!!.startIndex)
    }

    @Test fun albumShuffleUsesShuffleSongs() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { albumSongsFlow[1] = MutableStateFlow(listOf(song(1), song(2))) }
        val conn = FakePlayerConnection()
        val vm = AlbumDetailViewModel(1, repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.shuffle()
        assertEquals(listOf(1L, 2L), conn.lastShuffle!!.map(Song::id))
    }

    @Test fun artistPlayAndShuffleUseArtistSongs() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { artistSongsFlow["a"] = MutableStateFlow(listOf(song(4), song(5))) }
        val conn = FakePlayerConnection()
        val vm = ArtistDetailViewModel("a", repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.play(1)
        assertEquals(listOf(4L, 5L) to 1, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
        vm.shuffle()
        assertEquals(listOf(4L, 5L), conn.lastShuffle!!.map(Song::id))
    }

    @Test fun folderPlayIncludesSubfolders() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(
                song(1, relativePath = "Music/A/"),
                song(2, relativePath = "Music/A/B/"),
                song(3, relativePath = "Music/C/"),
            )
        }
        val conn = FakePlayerConnection()
        val vm = FolderViewModel("Music/A/", repo, conn, FakeFavoritesRepository())
        vm.play()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), conn.lastPlay!!.songs.map(Song::id))
        assertEquals(0, conn.lastPlay!!.startIndex)
        vm.shuffle()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), conn.lastShuffle!!.map(Song::id))
    }

    @Test fun folderSongTapQueuesOnlyDirectSongs() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            folderSongsFlow["Music/A/"] = MutableStateFlow(listOf(song(1), song(9)))
        }
        val conn = FakePlayerConnection()
        val vm = FolderViewModel("Music/A/", repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.playSongInFolder(1)
        assertEquals(listOf(1L, 9L) to 1, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun albumStateCarriesFavoritesAndUpdatesLive() = runTest(main.dispatcher) {
        val favorites = FakeFavoritesRepository(setOf(2L))
        val vm = AlbumDetailViewModel(1, FakeLibraryRepository(), FakePlayerConnection(), favorites)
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

    @Test fun artistStateCarriesFavoritesAndUpdatesLive() = runTest(main.dispatcher) {
        val favorites = FakeFavoritesRepository(setOf(2L))
        val vm = ArtistDetailViewModel("a", FakeLibraryRepository(), FakePlayerConnection(), favorites)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(setOf(2L), vm.uiState.value.favoriteIds)
        favorites.toggle(5)
        advanceUntilIdle()
        assertEquals(setOf(2L, 5L), vm.uiState.value.favoriteIds)
    }

    @Test fun folderStateCarriesFavoritesAndUpdatesLive() = runTest(main.dispatcher) {
        val favorites = FakeFavoritesRepository(setOf(2L))
        val vm = FolderViewModel("Music/A/", FakeLibraryRepository(), FakePlayerConnection(), favorites)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(setOf(2L), vm.uiState.value.favoriteIds)
        favorites.toggle(2)
        advanceUntilIdle()
        assertEquals(emptySet<Long>(), vm.uiState.value.favoriteIds)
    }
}
