package com.thelukez.unsalted.domain.playback

import android.os.Bundle

sealed interface SleepTimerState {
    data object Off : SleepTimerState

    /** [endAtElapsedMs] is on the `SystemClock.elapsedRealtime` clock. */
    data class Until(val endAtElapsedMs: Long) : SleepTimerState

    data object EndOfTrack : SleepTimerState
}

const val EXTRA_SLEEP_END_ELAPSED_MS = "sleep_end_elapsed_ms"
const val EXTRA_SLEEP_END_OF_TRACK = "sleep_end_of_track"

fun SleepTimerState.toExtras(): Bundle = Bundle().apply {
    when (val state = this@toExtras) {
        SleepTimerState.Off -> Unit
        is SleepTimerState.Until -> putLong(EXTRA_SLEEP_END_ELAPSED_MS, state.endAtElapsedMs)
        SleepTimerState.EndOfTrack -> putBoolean(EXTRA_SLEEP_END_OF_TRACK, true)
    }
}

fun sleepTimerStateFrom(extras: Bundle): SleepTimerState = when {
    extras.containsKey(EXTRA_SLEEP_END_ELAPSED_MS) -> SleepTimerState.Until(extras.getLong(EXTRA_SLEEP_END_ELAPSED_MS))
    extras.getBoolean(EXTRA_SLEEP_END_OF_TRACK, false) -> SleepTimerState.EndOfTrack
    else -> SleepTimerState.Off
}
