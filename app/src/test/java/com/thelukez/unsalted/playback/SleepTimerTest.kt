package com.thelukez.unsalted.playback

import androidx.media3.common.Player
import com.thelukez.unsalted.domain.playback.SleepTimerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    private class FakeTarget : SleepTimerTarget {
        override var volume: Float = 1f
        override var pauseAtEndOfMediaItems: Boolean = false
        var pauses = 0

        override fun pause() {
            pauses++
        }
    }

    private val target = FakeTarget()

    private fun TestScope.newTimer() = SleepTimer(backgroundScope, { testScheduler.currentTime }, target)

    /**
     * `elapsedRealtime`: follows the coroutine delay clock while the CPU is awake and also counts [slept]
     * time, during which the delay clock stands still (the CPU asleep).
     */
    private class WallClock(private val scheduler: TestCoroutineScheduler, var slept: Long = 0L) {
        val now: Long get() = scheduler.currentTime + slept
    }

    private fun TestScope.wallClock() = WallClock(testScheduler)

    @Test fun pausesAfterDurationWithFade() = runTest {
        val timer = newTimer()
        timer.start(60_000)
        advanceTimeBy(49_999)
        assertEquals(1f, target.volume)
        advanceTimeBy(5_001)
        assertTrue(target.volume in 0.4f..0.6f)
        advanceTimeBy(5_100)
        assertEquals(1, target.pauses)
        assertEquals(1f, target.volume)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    // The longest timer the custom field accepts: 720 minutes, not a second earlier or later.
    @Test fun longestTimerPausesAtTwelveHours() = runTest {
        val timer = newTimer()
        val longestMs = SleepTimer.MAX_MINUTES * 60_000L
        assertEquals(43_200_000L, longestMs)
        timer.start(longestMs)
        assertEquals(SleepTimerState.Until(longestMs), timer.state.value)
        advanceTimeBy(longestMs - SleepTimer.FADE_MS - 1)
        assertEquals(1f, target.volume)
        assertEquals(0, target.pauses)
        advanceTimeBy(SleepTimer.FADE_MS + 200)
        assertEquals(1, target.pauses)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test fun startPublishesEndTime() = runTest {
        val timer = newTimer()
        advanceTimeBy(1_000)
        timer.start(60_000)
        assertEquals(SleepTimerState.Until(61_000), timer.state.value)
    }

    @Test fun cancelDuringFadeRestoresVolume() = runTest {
        val timer = newTimer()
        timer.start(20_000)
        advanceTimeBy(15_000)
        assertTrue(target.volume < 1f)
        timer.cancel()
        assertEquals(1f, target.volume)
        assertEquals(0, target.pauses)
        assertEquals(SleepTimerState.Off, timer.state.value)
        advanceTimeBy(60_000)
        assertEquals(0, target.pauses)
    }

    @Test fun firesWhilePausedRestoresVolume() = runTest {
        val timer = newTimer()
        timer.start(5_000)
        advanceTimeBy(6_000)
        assertEquals(1f, target.volume)
    }

    @Test fun restartReplacesTimer() = runTest {
        val timer = newTimer()
        timer.start(60_000)
        timer.start(10_000)
        advanceTimeBy(10_100)
        assertEquals(1, target.pauses)
        advanceTimeBy(60_000)
        assertEquals(1, target.pauses)
    }

    @Test fun endOfTrackUsesPauseAtEnd() = runTest {
        val timer = newTimer()
        timer.startEndOfTrack()
        assertTrue(target.pauseAtEndOfMediaItems)
        assertEquals(SleepTimerState.EndOfTrack, timer.state.value)
        timer.onPausedAtEndOfItem()
        assertFalse(target.pauseAtEndOfMediaItems)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test fun startReplacesEndOfTrack() = runTest {
        val timer = newTimer()
        timer.startEndOfTrack()
        timer.start(10_000)
        assertFalse(target.pauseAtEndOfMediaItems)
    }

    @Test fun endOfTrackReplacesRunningTimer() = runTest {
        val timer = newTimer()
        timer.start(20_000)
        advanceTimeBy(15_000)
        timer.startEndOfTrack()
        assertEquals(1f, target.volume)
        advanceTimeBy(60_000)
        assertEquals(0, target.pauses)
        assertEquals(SleepTimerState.EndOfTrack, timer.state.value)
    }

    @Test fun cancelClearsEndOfTrack() = runTest {
        val timer = newTimer()
        timer.startEndOfTrack()
        timer.cancel()
        assertFalse(target.pauseAtEndOfMediaItems)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test fun playbackStartingAfterTheCpuSleptPastTheEndCancelsTheTimer() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        timer.start(60_000)
        advanceTimeBy(20_000)
        // The phone is paused with the screen off for two hours: elapsedRealtime runs, the delay does not.
        wall.slept += 2 * 60 * 60_000
        timer.onPlaybackStarted()
        assertEquals(SleepTimerState.Off, timer.state.value)
        advanceTimeBy(60 * 60_000)
        assertEquals(0, target.pauses)
        assertEquals(1f, target.volume)
    }

    @Test fun playbackStartingBeforeTheEndKeepsTheTimer() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        timer.start(60_000)
        advanceTimeBy(20_000)
        timer.onPlaybackStarted()
        assertEquals(SleepTimerState.Until(60_000), timer.state.value)
    }

    @Test fun playbackStartingDoesNotTouchEndOfTrack() = runTest {
        val timer = newTimer()
        timer.startEndOfTrack()
        timer.onPlaybackStarted()
        assertEquals(SleepTimerState.EndOfTrack, timer.state.value)
        assertTrue(target.pauseAtEndOfMediaItems)
    }

    @Test fun playbackStartingAfterASleepThatEndedBeforeTheEndFadesAndPausesAtTheEndTime() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        timer.start(60_000)
        advanceTimeBy(20_000)
        // Paused with the screen off: 30 s of elapsedRealtime pass, the delay still has 30 s to go.
        wall.slept += 30_000
        timer.onPlaybackStarted()
        assertEquals(SleepTimerState.Until(60_000), timer.state.value)
        advanceTimeBy(5_000)
        assertTrue(target.volume in 0.4f..0.6f)
        assertEquals(0, target.pauses)
        advanceTimeBy(4_900)
        assertEquals(0, target.pauses)
        advanceTimeBy(300)
        assertEquals(1, target.pauses)
        assertEquals(1f, target.volume)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test fun playbackStartingWithMuchTimeLeftStillPausesAtTheEndTime() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        timer.start(60_000)
        advanceTimeBy(5_000)
        wall.slept += 10_000
        timer.onPlaybackStarted()
        advanceTimeBy(44_900)
        assertTrue(target.volume < 0.1f) // the fade ran on schedule
        assertEquals(0, target.pauses)
        advanceTimeBy(300)
        assertEquals(1, target.pauses)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test fun isPlayingTrueStartsCountdownWhenPlayWhenReadyUnchanged() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        val listener = SleepTimerPlayerListener(timer)
        timer.start(60_000)
        advanceTimeBy(20_000)
        // The queue ended while playWhenReady stayed true, then play restarted it: only isPlaying changes.
        wall.slept += 2 * 60 * 60_000
        listener.onIsPlayingChanged(true)
        assertEquals(SleepTimerState.Off, timer.state.value)
        advanceTimeBy(60 * 60_000)
        assertEquals(0, target.pauses)
    }

    @Test fun playWhenReadyTrueStillStartsCountdown() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        val listener = SleepTimerPlayerListener(timer)
        timer.start(60_000)
        advanceTimeBy(20_000)
        wall.slept += 2 * 60 * 60_000
        listener.onPlayWhenReadyChanged(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test fun endOfItemPauseCancelsEndOfTrackTimer() = runTest {
        val timer = newTimer()
        val listener = SleepTimerPlayerListener(timer)
        timer.startEndOfTrack()
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test fun pausingForAnotherReasonKeepsTheEndOfTrackTimer() = runTest {
        val timer = newTimer()
        val listener = SleepTimerPlayerListener(timer)
        timer.startEndOfTrack()
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        listener.onIsPlayingChanged(false)
        assertEquals(SleepTimerState.EndOfTrack, timer.state.value)
        assertTrue(target.pauseAtEndOfMediaItems)
    }

    @Test fun stoppingPlaybackDoesNotStartOrCancelTheCountdown() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        val listener = SleepTimerPlayerListener(timer)
        timer.start(60_000)
        advanceTimeBy(20_000)
        wall.slept += 2 * 60 * 60_000
        listener.onIsPlayingChanged(false)
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        // Only a start of playback checks the end time; a pause leaves the state as it is.
        assertEquals(SleepTimerState.Until(60_000), timer.state.value)
    }

    @Test fun onPlaybackStartedTwiceKeepsOneCountdown() = runTest {
        val wall = wallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        timer.start(60_000)
        advanceTimeBy(5_000)
        wall.slept += 10_000
        timer.onPlaybackStarted()
        timer.onPlaybackStarted()
        advanceTimeBy(44_900)
        assertEquals(0, target.pauses)
        advanceTimeBy(300)
        assertEquals(1, target.pauses)
        advanceTimeBy(60_000)
        assertEquals(1, target.pauses)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }
}
