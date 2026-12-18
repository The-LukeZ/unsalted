package com.thelukez.unsalted.playback

import androidx.media3.common.Player

enum class SkipDecision { SkipToNext, Stop }

/** Decides whether to skip a failed item or stop, so a queue of unplayable files can't loop forever. */
class ErrorSkipPolicy {
    private var consecutiveFailures = 0
    private var skipPending = false

    fun onItemFailed(hasNext: Boolean, queueSize: Int): SkipDecision {
        consecutiveFailures++
        if (!hasNext || consecutiveFailures >= queueSize) {
            consecutiveFailures = 0
            skipPending = false
            return SkipDecision.Stop
        }
        skipPending = true
        return SkipDecision.SkipToNext
    }

    /** An item started playing: the failure streak is over. */
    fun onItemStarted() {
        consecutiveFailures = 0
    }

    /**
     * Forgets the failure streak. The streak keeps counting while paused: that is what stops a loop of unplayable
     * files.
     */
    fun reset() {
        consecutiveFailures = 0
    }

    /**
     * The queue was replaced or the user picked a song: a new streak starts. The seek that carries out our own
     * [SkipDecision.SkipToNext] reports the same `SEEK` reason, so that one transition is not the user's.
     */
    fun onMediaItemTransition(reason: Int) {
        val ownSkip = skipPending
        skipPending = false
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED ||
            (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && !ownSkip)
        ) {
            reset()
        }
    }
}
