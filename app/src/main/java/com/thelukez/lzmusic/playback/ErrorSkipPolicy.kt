package com.thelukez.lzmusic.playback

enum class SkipDecision { SkipToNext, Stop }

/** Decides whether to skip a failed item or stop, so a queue of unplayable files can't loop forever. */
class ErrorSkipPolicy {
    private var consecutiveFailures = 0

    fun onItemFailed(hasNext: Boolean, queueSize: Int): SkipDecision {
        consecutiveFailures++
        if (!hasNext || consecutiveFailures >= queueSize) {
            consecutiveFailures = 0
            return SkipDecision.Stop
        }
        return SkipDecision.SkipToNext
    }

    /** An item started playing: the failure streak is over. */
    fun onItemStarted() {
        consecutiveFailures = 0
    }
}
