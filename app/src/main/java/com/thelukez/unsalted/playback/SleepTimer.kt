package com.thelukez.unsalted.playback

import android.os.Bundle
import androidx.media3.common.Player
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.domain.playback.toExtras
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
    private var fadeMs = FADE_MS

    /** Replaces any running timer. */
    fun start(durationMs: Long) {
        reset()
        val endAt = clock() + durationMs
        _state.value = SleepTimerState.Until(endAt)
        countDown(endAt, minOf(FADE_MS, durationMs))
    }

    /** Runs the countdown to [endAt] (on [clock]) as a new job; the remaining delay is computed from [clock] now. */
    private fun countDown(endAt: Long, fadeMs: Long) {
        this.fadeMs = fadeMs
        job?.cancel()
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
     * while the CPU sleeps (paused, screen off), but [clock] keeps running. So a timer whose end time passed
     * meanwhile is stale and is cancelled, and a timer with time left gets its delay recomputed from [clock],
     * so the fade and the pause land at the end time and not later by the length of the sleep. While playing
     * the CPU stays awake (the player holds a wake lock), so no periodic re-check is needed.
     */
    fun onPlaybackStarted() {
        val current = _state.value as? SleepTimerState.Until ?: return
        if (clock() >= current.endAtElapsedMs) cancel() else countDown(current.endAtElapsedMs, fadeMs)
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
        /** Longest timer the custom field accepts, in minutes. */
        const val MAX_MINUTES = 720
        const val FADE_MS = 10_000L
        const val FADE_STEP_MS = 100L
    }
}

/**
 * Tells the sleep timer when playback starts and when the player paused because the current song ended.
 * Playback starts through either callback: play pressed on a finished or stopped queue leaves `playWhenReady`
 * true and changes only `isPlaying`. [SleepTimer.onPlaybackStarted] is idempotent, so both may fire.
 */
internal class SleepTimerPlayerListener(private val timer: SleepTimer) : Player.Listener {
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) timer.onPlaybackStarted()
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) timer.onPausedAtEndOfItem()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) timer.onPlaybackStarted()
    }
}

/** The one extras bundle the service publishes: the audio session id plus the sleep timer state. */
fun serviceSessionExtras(audioSessionId: Int, sleepTimer: SleepTimerState): Bundle =
    AudioEffectSession.sessionExtras(audioSessionId).apply { putAll(sleepTimer.toExtras()) }
