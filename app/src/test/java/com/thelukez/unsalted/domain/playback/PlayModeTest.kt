package com.thelukez.unsalted.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayModeTest {
    @Test fun repeatModeNextCycles() {
        assertEquals(
            listOf(RepeatMode.All, RepeatMode.One, RepeatMode.Off),
            listOf(RepeatMode.Off.next(), RepeatMode.All.next(), RepeatMode.One.next()),
        )
    }

    @Test fun cycleFollowsSpecOrder() {
        val seen = generateSequence(PlayMode()) { it.nextInCycle() }.take(5).toList()
        assertEquals(listOf(PlayMode(false, RepeatMode.Off), PlayMode(false, RepeatMode.All),
            PlayMode(false, RepeatMode.One), PlayMode(true, RepeatMode.All), PlayMode(false, RepeatMode.Off)), seen)
        assertEquals(listOf(CycleIcon.RepeatOff, CycleIcon.RepeatAll, CycleIcon.RepeatOne, CycleIcon.Shuffle), seen.take(4).map { it.cycleIcon() })
    }

    @Test fun shuffleOutsideCycleShowsShuffleAndGoesOff() {
        for (r in listOf(RepeatMode.Off, RepeatMode.One)) {
            assertEquals(CycleIcon.Shuffle, PlayMode(true, r).cycleIcon()); assertEquals(PlayMode(), PlayMode(true, r).nextInCycle())
        }
    }
}
