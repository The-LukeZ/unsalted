package com.thelukez.lzmusic.ui.detail

import com.thelukez.lzmusic.testing.album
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

    /**
     * Phone bug: after a tag edit, MediaStore filed the album's songs under a new album ID, so the open album screen
     * found no album until it was reopened. The screen follows its songs to their new album instead.
     */
    @Test fun albumFollowsItsSongsToANewAlbumId() = runTest(main.dispatcher) {
        val before = listOf(song(1, albumId = 10), song(2, albumId = 10))
        val after = before.map { it.copy(albumId = 20, albumArtist = "Shakira") }
        val repo = FakeLibraryRepository().apply {
            albumFlow[10] = MutableStateFlow(com.thelukez.lzmusic.testing.album(10))
            albumSongsFlow[10] = MutableStateFlow(before)
            albumFlow[20] = MutableStateFlow(com.thelukez.lzmusic.testing.album(20))
            albumSongsFlow[20] = MutableStateFlow(after)
            songsFlow.value = before
        }
        val vm = AlbumDetailViewModel(10, repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(10L, vm.uiState.value.album?.id)

        repo.songsFlow.value = after
        repo.albumFlow.getValue(10).value = null
        repo.albumSongsFlow.getValue(10).value = emptyList()
        advanceUntilIdle()

        assertEquals(20L, vm.uiState.value.album?.id)
        assertEquals(after, vm.uiState.value.songs)
    }

    @Test fun albumWhoseSongsAreGoneStaysMissing() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            albumFlow[10] = MutableStateFlow(com.thelukez.lzmusic.testing.album(10))
            albumSongsFlow[10] = MutableStateFlow(listOf(song(1, albumId = 10)))
            songsFlow.value = listOf(song(1, albumId = 10))
        }
        val vm = AlbumDetailViewModel(10, repo, FakePlayerConnection(), FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        repo.songsFlow.value = emptyList()
        repo.albumFlow.getValue(10).value = null
        repo.albumSongsFlow.getValue(10).value = emptyList()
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
            album = album(1, "A", "The Band"),
            songs = listOf(song(1, artist = "the band")),
            isLoaded = true,
        )
        assertEquals(normalizeKey("The Band"), state.artistKey)
    }

    @Test fun albumArtistKeyNullWhenNoSongHasThatArtist() {
        val state = AlbumDetailUiState(
            album = album(1, "A", "Album Artist Tag"),
            songs = listOf(song(1, artist = "Someone Else")),
            isLoaded = true,
        )
        assertNull(state.artistKey)
    }

    @Test fun albumArtistKeyNullForVariousOrUnknown() {
        val various = album(1, "A", null, isVariousArtists = true, songCount = 2)
        assertNull(AlbumDetailUiState(various, listOf(song(1, artist = null)), true).artistKey)
        val unknown = album(1, "A", null)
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

    @Test fun albumPlayFromStartsAtTappedSong() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            albumSongsFlow[1] = MutableStateFlow(listOf(song(1), song(2), song(3)))
        }
        val conn = FakePlayerConnection()
        val vm = AlbumDetailViewModel(1, repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.playFrom(3)
        assertEquals(listOf(1L, 2L, 3L) to 2, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun albumPlayFromIgnoresASongThatLeftTheAlbum() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { albumSongsFlow[1] = MutableStateFlow(listOf(song(1), song(2))) }
        val conn = FakePlayerConnection()
        val vm = AlbumDetailViewModel(1, repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.playFrom(99)
        assertNull(conn.lastPlay)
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
        vm.playSong(song(5))
        assertEquals(listOf(4L, 5L) to 1, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
        vm.shuffle()
        assertEquals(listOf(4L, 5L), conn.lastShuffle!!.map(Song::id))
    }

    @Test fun artistPlayStartsAtTheFirstSong() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { artistSongsFlow["a"] = MutableStateFlow(listOf(song(4), song(5))) }
        val conn = FakePlayerConnection()
        val vm = ArtistDetailViewModel("a", repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.play()
        assertEquals(listOf(4L, 5L) to 0, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun artistTapFindsTheSongAfterTheListChanged() = runTest(main.dispatcher) {
        val songs = MutableStateFlow(listOf(song(4), song(5), song(6)))
        val repo = FakeLibraryRepository().apply { artistSongsFlow["a"] = songs }
        val conn = FakePlayerConnection()
        val vm = ArtistDetailViewModel("a", repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val tapped = vm.uiState.value.songs[2]
        songs.value = listOf(song(3), song(4), song(5), song(6))
        advanceUntilIdle()
        vm.playSong(tapped)
        assertEquals(listOf(3L, 4L, 5L, 6L) to 3, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun folderTapFindsTheSongAfterTheListChanged() = runTest(main.dispatcher) {
        val songs = MutableStateFlow(listOf(song(1), song(9)))
        val repo = FakeLibraryRepository().apply { folderSongsFlow["Music/A/"] = songs }
        val conn = FakePlayerConnection()
        val vm = FolderViewModel("Music/A/", repo, conn, FakeFavoritesRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val tapped = vm.uiState.value.songs[1]
        songs.value = listOf(song(0), song(1), song(9))
        advanceUntilIdle()
        vm.playSongInFolder(tapped)
        assertEquals(listOf(0L, 1L, 9L) to 2, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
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
        vm.playSongInFolder(song(9))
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

    @Test fun albumPlaySongsKeepsGivenOrder() = runTest(main.dispatcher) {
        val conn = FakePlayerConnection()
        val vm = AlbumDetailViewModel(1, FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.playSongs(listOf(song(3), song(1)))
        assertEquals(listOf(3L, 1L) to 0, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun albumAddToQueueKeepsGivenOrder() = runTest(main.dispatcher) {
        val conn = FakePlayerConnection()
        val vm = AlbumDetailViewModel(1, FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.addToQueue(listOf(song(3), song(1)))
        assertEquals(listOf(3L, 1L), conn.lastAddToQueue!!.map(Song::id))
    }

    @Test fun artistPlaySongsAndAddToQueueKeepGivenOrder() = runTest(main.dispatcher) {
        val conn = FakePlayerConnection()
        val vm = ArtistDetailViewModel("a", FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.playSongs(listOf(song(5), song(4)))
        assertEquals(listOf(5L, 4L) to 0, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
        vm.addToQueue(listOf(song(6), song(4)))
        assertEquals(listOf(6L, 4L), conn.lastAddToQueue!!.map(Song::id))
    }

    @Test fun folderPlaySongsAndAddToQueueKeepGivenOrder() = runTest(main.dispatcher) {
        val conn = FakePlayerConnection()
        val vm = FolderViewModel("Music/A/", FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.playSongs(listOf(song(9), song(1)))
        assertEquals(listOf(9L, 1L) to 0, conn.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
        vm.addToQueue(listOf(song(2), song(1)))
        assertEquals(listOf(2L, 1L), conn.lastAddToQueue!!.map(Song::id))
    }

    @Test fun emptySelectionDoesNotTouchThePlayer() = runTest(main.dispatcher) {
        val conn = FakePlayerConnection()
        val vm = AlbumDetailViewModel(1, FakeLibraryRepository(), conn, FakeFavoritesRepository())
        vm.playSongs(emptyList())
        vm.addToQueue(emptyList())
        assertNull(conn.lastPlay)
        assertNull(conn.lastAddToQueue)
    }
}
