package com.thelukez.lzmusic.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorSkipPolicyTest {
    @Test fun skipsWhileOthersRemain() {
        val p = ErrorSkipPolicy()
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(hasNext = true, queueSize = 3))
    }

    @Test fun stopsWhenEveryItemFailed() {
        val p = ErrorSkipPolicy()
        repeat(2) { p.onItemFailed(true, 3) } // repeat-all queue: hasNext stays true
        assertEquals(SkipDecision.Stop, p.onItemFailed(true, 3))
    }

    @Test fun successResetsCount() {
        val p = ErrorSkipPolicy()
        p.onItemFailed(true, 2)
        p.onItemStarted()
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 2))
    }

    @Test fun stopsAtEndOfQueue() {
        assertEquals(SkipDecision.Stop, ErrorSkipPolicy().onItemFailed(hasNext = false, queueSize = 5))
    }
}
