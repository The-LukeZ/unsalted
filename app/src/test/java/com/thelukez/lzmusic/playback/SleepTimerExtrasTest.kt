package com.thelukez.lzmusic.playback

import com.thelukez.lzmusic.domain.playback.SleepTimerState
import com.thelukez.lzmusic.domain.playback.sleepTimerStateFrom
import com.thelukez.lzmusic.domain.playback.toExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SleepTimerExtrasTest {
    private val states = listOf(SleepTimerState.Off, SleepTimerState.Until(123), SleepTimerState.EndOfTrack)

    @Test fun stateRoundTripsThroughExtras() {
        for (s in states) assertEquals(s, sleepTimerStateFrom(s.toExtras()))
    }

    @Test fun sessionExtrasKeepAudioSessionIdAndTimer() {
        for (s in states) {
            val extras = serviceSessionExtras(42, s)
            assertEquals(42, AudioEffectSession.sessionIdFrom(extras))
            assertEquals(s, sleepTimerStateFrom(extras))
        }
    }

    @Test fun sleepCommandsAreOnlyForTheAppsOwnController() {
        val own = "com.thelukez.lzmusic"
        assertTrue(canUseSleepTimerCommands(false, own, own))
        assertEquals(false, canUseSleepTimerCommands(true, own, own))
        assertEquals(false, canUseSleepTimerCommands(false, "com.example.auto", own))
        assertEquals(false, canUseSleepTimerCommands(false, "$own.evil", own))
    }
}
