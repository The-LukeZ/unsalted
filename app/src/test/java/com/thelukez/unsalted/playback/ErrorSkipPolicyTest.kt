package com.thelukez.unsalted.playback

import androidx.media3.common.Player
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

    @Test fun resetClearsStreak() {
        val p = ErrorSkipPolicy()
        repeat(2) { p.onItemFailed(true, 3) }
        p.reset()
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 3))
    }

    @Test fun skipsUntilEveryItemFailed() {
        val p = ErrorSkipPolicy()
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 3))
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 3))
        assertEquals(SkipDecision.Stop, p.onItemFailed(true, 3))
    }

    @Test fun queueReplacedResetsStreak() {
        val p = ErrorSkipPolicy()
        repeat(2) { p.onItemFailed(true, 3) }
        p.onMediaItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 3))
    }

    @Test fun userSeekResetsStreak() {
        val p = ErrorSkipPolicy()
        repeat(2) {
            p.onItemFailed(true, 3)
            p.onMediaItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) // our own skip
        }
        p.onMediaItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 3))
    }

    @Test fun theSeekOfOurOwnErrorSkipKeepsTheStreak() {
        val p = ErrorSkipPolicy()
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 3))
        p.onMediaItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) // seekToNextMediaItem
        assertEquals(SkipDecision.SkipToNext, p.onItemFailed(true, 3))
        p.onMediaItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        assertEquals(SkipDecision.Stop, p.onItemFailed(true, 3))
    }

    @Test fun autoAndRepeatTransitionsKeepTheStreak() {
        val p = ErrorSkipPolicy()
        repeat(2) { p.onItemFailed(true, 3) }
        p.onMediaItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        p.onMediaItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
        assertEquals(SkipDecision.Stop, p.onItemFailed(true, 3))
    }
}
