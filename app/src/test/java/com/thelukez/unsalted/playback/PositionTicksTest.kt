package com.thelukez.unsalted.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PositionTicksTest {
    @Test fun pausedEmitsOnceThenReEmitsOnDiscontinuity() = runTest {
        var position = 0L
        val playing = MutableStateFlow(false)
        val discontinuities = MutableStateFlow(0)
        val seen = mutableListOf<Long>()
        backgroundScope.launch { positionTicks(playing, discontinuities, 250, { position }).collect { seen += it } }
        runCurrent()
        assertEquals(listOf(0L), seen)

        // The controller connects with the song paused at 42 s: only the discontinuity bump refreshes it.
        position = 42_000
        discontinuities.value++
        runCurrent()
        assertEquals(listOf(0L, 42_000L), seen)
    }

    @Test fun playingEmitsEveryIntervalAndStopsWhenPaused() = runTest {
        var position = 0L
        val playing = MutableStateFlow(true)
        val seen = mutableListOf<Long>()
        backgroundScope.launch {
            positionTicks(
                playing,
                MutableStateFlow(0),
                250,
                { position.also { position += 250 } },
            ).collect { seen += it }
        }
        runCurrent()
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf(0L, 250L, 500L), seen)

        playing.value = false
        runCurrent()
        val afterPause = seen.size
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(afterPause, seen.size)
    }
}
