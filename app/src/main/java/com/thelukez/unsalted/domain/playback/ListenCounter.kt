package com.thelukez.unsalted.domain.playback

/** A play counts after at most this much playing time, however long the song is. */
const val PLAY_COUNT_CAP_MS = 240_000L

/** Playing time after which a song of [durationMs] counts as played: half of it, at most 4 minutes; 4 minutes if unknown. */
fun playThresholdMs(durationMs: Long): Long =
    if (durationMs <= 0) PLAY_COUNT_CAP_MS else minOf(durationMs / 2, PLAY_COUNT_CAP_MS)

/**
 * Accumulates real playing time for one queue occurrence. Times are monotonic ms (elapsedRealtime). Seeking
 * is not an input: it neither adds nor removes playing time. Not thread safe: use one thread (main).
 */
class ListenCounter {
    private var songId: Long? = null
    private var thresholdMs = PLAY_COUNT_CAP_MS
    private var playedMs = 0L
    private var playingSinceMs: Long? = null
    private var counted = false

    /** Starts a new occurrence, dropping the previous one. Call [takeCounted] first to keep a finished play. */
    fun startItem(songId: Long?, durationMs: Long, nowMs: Long, playing: Boolean) {
        this.songId = songId
        thresholdMs = playThresholdMs(durationMs)
        playedMs = 0L
        playingSinceMs = if (playing) nowMs else null
        counted = false
    }

    fun setPlaying(playing: Boolean, nowMs: Long) {
        val since = playingSinceMs
        if (playing && since == null) {
            playingSinceMs = nowMs
        } else if (!playing && since != null) {
            playedMs += nowMs - since
            playingSinceMs = null
        }
    }

    /** Playing time left until this occurrence counts; null when nothing can count (no song id, already counted). */
    fun remainingMs(nowMs: Long): Long? {
        if (songId == null || counted) return null
        return (thresholdMs - playedAt(nowMs)).coerceAtLeast(0L)
    }

    /** The song id, exactly once per occurrence, when the threshold has been reached at [nowMs]; else null. */
    fun takeCounted(nowMs: Long): Long? {
        val id = songId ?: return null
        if (counted || playedAt(nowMs) < thresholdMs) return null
        counted = true
        return id
    }

    private fun playedAt(nowMs: Long): Long = playedMs + (playingSinceMs?.let { nowMs - it } ?: 0L)
}
