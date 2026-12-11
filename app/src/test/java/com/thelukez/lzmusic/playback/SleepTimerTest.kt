package com.thelukez.lzmusic.playback

import com.thelukez.lzmusic.domain.playback.SleepTimerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
     * Wall clock (`elapsedRealtime`) that moves on its own, unlike the coroutine delay clock, which stands still
     * while the CPU sleeps. Moving [now] without advancing test time is the CPU sleeping.
     */
    private class WallClock(var now: Long = 0L)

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
        val wall = WallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        timer.start(60_000)
        advanceTimeBy(20_000)
        wall.now += 20_000
        // The phone is paused with the screen off for two hours: elapsedRealtime runs, the delay does not.
        wall.now += 2 * 60 * 60_000
        timer.onPlaybackStarted()
        assertEquals(SleepTimerState.Off, timer.state.value)
        advanceTimeBy(60 * 60_000)
        assertEquals(0, target.pauses)
        assertEquals(1f, target.volume)
    }

    @Test fun playbackStartingBeforeTheEndKeepsTheTimer() = runTest {
        val wall = WallClock()
        val timer = SleepTimer(backgroundScope, { wall.now }, target)
        timer.start(60_000)
        advanceTimeBy(20_000)
        wall.now += 20_000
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
}
