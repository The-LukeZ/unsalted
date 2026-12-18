package com.thelukez.unsalted.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListenCounterTest {
    @Test fun thresholdIsHalfOrFourMinutes() {
        assertEquals(90_000, playThresholdMs(180_000))
        assertEquals(240_000, playThresholdMs(600_000))
        assertEquals(240_000, playThresholdMs(0))
    }

    @Test fun countsOnceAfterHalf() {
        val c = ListenCounter()
        c.startItem(7, 180_000, nowMs = 0, playing = true)
        assertNull(c.takeCounted(89_999))
        assertEquals(7L, c.takeCounted(90_000))
        assertNull(c.takeCounted(200_000))
    }

    @Test fun pausedTimeDoesNotCount() {
        val c = ListenCounter()
        c.startItem(7, 180_000, 0, playing = true)
        c.setPlaying(false, 60_000)
        assertNull(c.takeCounted(500_000))
        c.setPlaying(true, 500_000)
        assertEquals(30_000L, c.remainingMs(500_000))
        assertEquals(7L, c.takeCounted(530_000))
    }

    @Test fun seekForwardAddsNoTime() {
        // A seek changes no counter state: 10 s played then the user seeks to 95%; still 80 s remaining.
        val c = ListenCounter()
        c.startItem(7, 180_000, 0, playing = true)
        assertEquals(80_000L, c.remainingMs(10_000))
    }

    @Test fun eachRepeatOneLoopCounts() {
        val c = ListenCounter()
        c.startItem(7, 10_000, 0, true)
        assertEquals(7L, c.takeCounted(10_000))
        c.startItem(7, 10_000, 10_000, true)
        assertEquals(7L, c.takeCounted(20_000))
    }

    @Test fun noSongIdNeverCounts() {
        val c = ListenCounter()
        c.startItem(null, 10_000, 0, true)
        assertNull(c.remainingMs(0))
        assertNull(c.takeCounted(99_000))
    }

    @Test fun skipBeforeThresholdDoesNotCount() {
        val c = ListenCounter()
        c.startItem(7, 180_000, 0, true)
        c.startItem(8, 180_000, 5_000, true)
        assertNull(c.takeCounted(5_000))
    }

    @Test fun startedPausedCountsOnlyAfterResume() {
        val c = ListenCounter()
        c.startItem(7, 10_000, 0, playing = false)
        assertNull(c.takeCounted(50_000))
        c.setPlaying(true, 50_000)
        assertEquals(7L, c.takeCounted(60_000))
    }

    @Test fun alreadyCountedHasNoRemaining() {
        val c = ListenCounter()
        c.startItem(7, 10_000, 0, true)
        assertEquals(7L, c.takeCounted(5_000))
        assertNull(c.remainingMs(6_000))
    }

    @Test fun repeatedSetPlayingDoesNotDoubleCount() {
        val c = ListenCounter()
        c.startItem(7, 100_000, 0, true)
        c.setPlaying(true, 20_000)
        assertEquals(30_000L, c.remainingMs(20_000))
    }
}
