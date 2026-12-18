package com.thelukez.unsalted.ui.player

import android.graphics.Color
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.playback.QueueEntry
import com.thelukez.unsalted.playback.SleepTimer
import com.thelukez.unsalted.testing.FakeArtworkColorSource
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    private fun viewModel(clock: () -> Long = { 0L }) = PlayerViewModel(conn, favorites, colors, clock)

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

    @Test fun toggleFavoriteFailureIsSwallowed() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(5))
        advanceUntilIdle()
        favorites.failure = IllegalStateException("disk full")
        vm.toggleFavorite()
        advanceUntilIdle()
        assertTrue(favorites.ids.value.isEmpty())
    }

    @Test fun toggleFavoriteWithoutCurrentSongDoesNothing() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.toggleFavorite()
        advanceUntilIdle()
        assertTrue(favorites.ids.value.isEmpty())
    }

    @Test fun backgroundFollowsSong() = runTest(main.dispatcher) {
        colors.swatches.value = mapOf(1L to Color.RED)
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1, albumId = 9))
        advanceUntilIdle()
        assertEquals(playerBackgroundArgb(Color.RED), vm.uiState.value.backgroundArgb)
    }

    /** Deferred Task 11 minor: the color was keyed on the album and stayed stale after a cover edit. */
    @Test fun backgroundFollowsACoverEditOfTheCurrentSong() = runTest(main.dispatcher) {
        colors.swatches.value = mapOf(1L to Color.RED)
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1, albumId = 9))
        advanceUntilIdle()

        colors.swatches.value = mapOf(1L to Color.BLUE)
        advanceUntilIdle()

        assertEquals(playerBackgroundArgb(Color.BLUE), vm.uiState.value.backgroundArgb)
    }

    @Test fun songWithoutArtUsesSurfaceBackground() = runTest(main.dispatcher) {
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

    // A song whose duration is not known yet (0): there is nothing to clamp to, so only a negative position is fixed.
    @Test fun seekWithoutADurationKeepsThePosition() = runTest(main.dispatcher) {
        val vm = viewModel()
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1), durationMs = 0)
        vm.seekTo(45_000)
        assertEquals(45_000L, conn.lastSeek)
        vm.seekTo(-5)
        assertEquals(0L, conn.lastSeek)
    }

    @Test fun seekToTheEndAndToTheStartIsAllowed() = runTest(main.dispatcher) {
        val vm = viewModel()
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1), durationMs = 180_000)
        vm.seekTo(180_000)
        assertEquals(180_000L, conn.lastSeek)
        vm.seekTo(0)
        assertEquals(0L, conn.lastSeek)
    }

    @Test fun transportActionsReachTheConnection() {
        val vm = viewModel()
        vm.togglePlayPause()
        vm.togglePlayPause()
        vm.next()
        vm.previous()
        vm.previous()
        vm.previous()
        assertEquals(2, conn.playPauseToggles)
        assertEquals(1, conn.nexts)
        assertEquals(3, conn.previouses)
    }

    @Test fun toggleShuffleFlipsTheCurrentMode() {
        val vm = viewModel()
        vm.toggleShuffle()
        vm.toggleShuffle()
        vm.toggleShuffle()
        assertEquals(listOf(true, false, true), conn.shuffleCalls)
    }

    @Test fun cycleRepeatGoesOffAllOneOff() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.cycleRepeat()
        vm.cycleRepeat()
        vm.cycleRepeat()
        assertEquals(listOf(RepeatMode.All, RepeatMode.One, RepeatMode.Off), conn.repeatCalls)
    }

    @Test fun presetStartsTimer() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.startSleepTimer(15)
        assertEquals(900_000L, conn.sleepTimerStarts.single())
    }

    @Test fun longestPresetAndOneMinuteBoundsReachTheConnection() {
        val vm = viewModel()
        vm.startSleepTimer(1)
        vm.startSleepTimer(SleepTimer.MAX_MINUTES)
        assertEquals(listOf(60_000L, 43_200_000L), conn.sleepTimerStarts)
    }

    @Test fun endOfTrackAndCancelReachTheConnection() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.startSleepTimerEndOfTrack()
        vm.cancelSleepTimer()
        assertEquals(1, conn.sleepTimerEndOfTrackStarts)
        assertEquals(1, conn.sleepTimerCancels)
    }

    @Test fun uiStateCarriesTheSleepTimer() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1))
        advanceUntilIdle()
        assertEquals(SleepTimerState.Off, vm.uiState.value.sleepTimer)
        vm.startSleepTimerEndOfTrack()
        advanceUntilIdle()
        assertEquals(SleepTimerState.EndOfTrack, vm.uiState.value.sleepTimer)
    }

    @Test fun remainingIsNullUnlessTimed() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.sleepRemainingMs.collect {} }
        advanceUntilIdle()
        assertNull(vm.sleepRemainingMs.value)
        conn.sleepTimerFlow.value = SleepTimerState.EndOfTrack
        advanceUntilIdle()
        assertNull(vm.sleepRemainingMs.value)
    }

    @Test fun remainingTicksOncePerSecondAndNeverGoesNegative() = runTest(main.dispatcher) {
        val clock = { testScheduler.currentTime }
        conn.clock = clock
        val vm = viewModel(clock)
        backgroundScope.launch { vm.sleepRemainingMs.collect {} }
        vm.startSleepTimer(1)
        runCurrent()
        assertEquals(60_000L, vm.sleepRemainingMs.value)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(59_000L, vm.sleepRemainingMs.value)
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(29_000L, vm.sleepRemainingMs.value)
        // The clock passes the end before the service reports Off.
        advanceTimeBy(40_000)
        runCurrent()
        assertEquals(0L, vm.sleepRemainingMs.value)
        conn.cancelSleepTimer()
        runCurrent()
        assertNull(vm.sleepRemainingMs.value)
    }

    @Test fun hasQueuedSongsIsTrueOnlyForQueuedSongsOtherThanTheCurrentOne() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1), currentIndex = 0)
        conn.queueFlow.value = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(2)))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.hasQueuedSongs)

        conn.queueFlow.value = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(2), userQueued = true))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasQueuedSongs)

        // The queued song starts playing: nothing else is queued.
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(2), currentIndex = 1)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.hasQueuedSongs)
    }

    @Test fun clearUserQueueGoesToTheConnection() {
        assertTrue(viewModel().clearUserQueue())
        assertEquals(1, conn.userQueueClears)
    }

    @Test fun clearUserQueueToastOnlyWhenConnected() {
        conn.clearUserQueueResult = false
        // The screen shows its toast only when this is true.
        assertFalse(viewModel().clearUserQueue())
    }
}
