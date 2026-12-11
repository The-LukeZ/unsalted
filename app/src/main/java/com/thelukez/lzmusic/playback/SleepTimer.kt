package com.thelukez.lzmusic.playback

import android.os.Bundle
import com.thelukez.lzmusic.domain.playback.SleepTimerState
import com.thelukez.lzmusic.domain.playback.toExtras
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the timer needs from the player; the service adapts its ExoPlayer. */
interface SleepTimerTarget {
    var volume: Float
    var pauseAtEndOfMediaItems: Boolean
    fun pause()
}

/**
 * Pauses playback after a duration, fading the volume out over the last [FADE_MS], or at the end of the
 * current track. [clock] is `SystemClock.elapsedRealtime`. Not thread safe: use one thread (main).
 */
class SleepTimer(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val target: SleepTimerTarget,
) {
    private val _state = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    val state: StateFlow<SleepTimerState> = _state

    private var job: Job? = null

    /** Replaces any running timer. */
    fun start(durationMs: Long) {
        reset()
        val endAt = clock() + durationMs
        _state.value = SleepTimerState.Until(endAt)
        val fadeMs = minOf(FADE_MS, durationMs)
        job = scope.launch {
            while (true) {
                val remaining = endAt - clock()
                if (remaining <= 0) break
                if (remaining > fadeMs) {
                    delay(remaining - fadeMs)
                } else {
                    target.volume = remaining.toFloat() / fadeMs
                    delay(minOf(FADE_STEP_MS, remaining))
                }
            }
            target.pause()
            restoreTarget()
            job = null
            _state.value = SleepTimerState.Off
        }
    }

    /** No fade: the song ends on its own and the player pauses. Replaces any running timer. */
    fun startEndOfTrack() {
        reset()
        target.pauseAtEndOfMediaItems = true
        _state.value = SleepTimerState.EndOfTrack
    }

    fun cancel() {
        reset()
        _state.value = SleepTimerState.Off
    }

    /**
     * Call when playback starts. The countdown is a coroutine delay, which runs on uptime and stands still
     * while the CPU sleeps (paused, screen off). A timer whose end time has passed on [clock] meanwhile is
     * stale: cancel it here instead of letting the delay wake up later and pause the new session.
     */
    fun onPlaybackStarted() {
        val current = _state.value
        if (current is SleepTimerState.Until && clock() >= current.endAtElapsedMs) cancel()
    }

    /** Call when the player paused because the media item ended. */
    fun onPausedAtEndOfItem() {
        if (_state.value != SleepTimerState.EndOfTrack) return
        cancel()
    }

    /** Stops the countdown and puts volume and pause-at-end back to normal. */
    private fun reset() {
        job?.cancel()
        job = null
        restoreTarget()
    }

    private fun restoreTarget() {
        target.volume = 1f
        target.pauseAtEndOfMediaItems = false
    }

    companion object {
        const val FADE_MS = 10_000L
        const val FADE_STEP_MS = 100L
    }
}

/** The one extras bundle the service publishes: the audio session id plus the sleep timer state. */
fun serviceSessionExtras(audioSessionId: Int, sleepTimer: SleepTimerState): Bundle =
    AudioEffectSession.sessionExtras(audioSessionId).apply { putAll(sleepTimer.toExtras()) }
