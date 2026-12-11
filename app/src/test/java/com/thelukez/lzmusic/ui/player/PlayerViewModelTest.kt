package com.thelukez.lzmusic.ui.player

import android.graphics.Color
import com.thelukez.lzmusic.domain.model.QueueItem
import com.thelukez.lzmusic.domain.playback.RepeatMode
import com.thelukez.lzmusic.testing.FakeArtworkColorSource
import com.thelukez.lzmusic.testing.FakeFavoritesRepository
import com.thelukez.lzmusic.testing.FakePlayerConnection
import com.thelukez.lzmusic.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun item(id: Long, albumId: Long = 1) = QueueItem(
    songId = id, title = "Song $id", artist = "Artist", album = "Album",
    albumId = albumId, artistKey = "artist", durationMs = 180_000,
)

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayerViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val conn = FakePlayerConnection()
    private val favorites = FakeFavoritesRepository()
    private val colors = FakeArtworkColorSource()

    private fun viewModel() = PlayerViewModel(conn, favorites, colors)

    @Test fun hiddenWithoutCurrentSong() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isVisible)
    }

    @Test fun audioSessionIdFollowsTheConnection() {
        val vm = viewModel()
        assertEquals(null, vm.audioSessionId.value)
        conn.audioSessionIdFlow.value = 12
        assertEquals(12, vm.audioSessionId.value)
    }

    @Test fun visibleWithCurrentSong()= runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1), isPlaying = true, durationMs = 1234)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isVisible)
        assertTrue(vm.uiState.value.isPlaying)
        assertEquals(1234L, vm.uiState.value.durationMs)
    }

    @Test fun favoriteFollowsCurrentSong() = runTest(main.dispatcher) {
        favorites.ids.value = setOf(2L)
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isFavorite)
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(2))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isFavorite)
    }

    @Test fun toggleFavoriteUsesCurrentSong() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(5))
        advanceUntilIdle()
        vm.toggleFavorite()
        advanceUntilIdle()
        assertTrue(5L in favorites.ids.value)
    }

    @Test fun toggleFavoriteWithoutCurrentSongDoesNothing() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.toggleFavorite()
        advanceUntilIdle()
        assertTrue(favorites.ids.value.isEmpty())
    }

    @Test fun backgroundFollowsAlbum() = runTest(main.dispatcher) {
        colors.swatches[9L] = Color.RED
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1, albumId = 9))
        advanceUntilIdle()
        assertEquals(playerBackgroundArgb(Color.RED), vm.uiState.value.backgroundArgb)
    }

    @Test fun albumWithoutArtUsesSurfaceBackground() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1, albumId = 3))
        advanceUntilIdle()
        assertEquals(0xFF1C1C20.toInt(), vm.uiState.value.backgroundArgb)
    }

    @Test fun seekClampsToDuration() = runTest(main.dispatcher) {
        val vm = viewModel()
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1), durationMs = 180_000)
        vm.seekTo(200_000)
        assertEquals(180_000L, conn.lastSeek)
        vm.seekTo(-5)
        assertEquals(0L, conn.lastSeek)
        vm.seekTo(90_000)
        assertEquals(90_000L, conn.lastSeek)
    }

    @Test fun cycleRepeatGoesOffAllOneOff() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.cycleRepeat()
        vm.cycleRepeat()
        vm.cycleRepeat()
        assertEquals(listOf(RepeatMode.All, RepeatMode.One, RepeatMode.Off), conn.repeatCalls)
    }
}
