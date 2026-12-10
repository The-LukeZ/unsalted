package com.thelukez.lzmusic.ui.detail

import com.thelukez.lzmusic.domain.model.Album
import com.thelukez.lzmusic.domain.text.normalizeKey
import com.thelukez.lzmusic.testing.FakeLibraryRepository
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
        val vm = AlbumDetailViewModel(1, repo)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.discCount)
    }

    @Test fun missingAlbumIsLoadedButNull() = runTest(main.dispatcher) {
        val vm = AlbumDetailViewModel(99, FakeLibraryRepository())
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLoaded)
        assertNull(vm.uiState.value.album)
    }

    @Test fun unknownArtistKeyLoadsSongs() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            artistSongsFlow[""] = MutableStateFlow(listOf(song(1, artist = null)))
        }
        val vm = ArtistDetailViewModel("", repo)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.songs.size)
    }

    @Test fun folderNameFromPath() {
        assertEquals("100%_Hits", FolderViewModel("Music/100%_Hits/", FakeLibraryRepository()).uiState.value.name)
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
}
