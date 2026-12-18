package com.thelukez.unsalted.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeToQueueTest {
    private val width = 1000f

    @Test fun belowThirtyPercentWithoutFlingSpringsBack() =
        assertFalse(swipeReachesThreshold(offsetPx = 299f, widthPx = width, velocityPx = 0f))

    @Test fun atThirtyPercentAdds() =
        assertTrue(swipeReachesThreshold(offsetPx = 300f, widthPx = width, velocityPx = 0f))

    @Test fun pastThirtyPercentAdds() =
        assertTrue(swipeReachesThreshold(offsetPx = 800f, widthPx = width, velocityPx = 0f))

    @Test fun fastFlingFromShortDistanceAdds() =
        assertTrue(swipeReachesThreshold(offsetPx = 150f, widthPx = width, velocityPx = 2_000f))

    @Test fun slowDragBelowThresholdSpringsBack() =
        assertFalse(swipeReachesThreshold(offsetPx = 150f, widthPx = width, velocityPx = 300f))

    @Test fun flingTowardStartNeverAdds() =
        assertFalse(swipeReachesThreshold(offsetPx = 150f, widthPx = width, velocityPx = -3_000f))

    @Test fun flingFromTinyOffsetDoesNotAdd() =
        assertFalse(swipeReachesThreshold(offsetPx = 20f, widthPx = width, velocityPx = 3_000f))

    @Test fun noOffsetNeverAdds() =
        assertFalse(swipeReachesThreshold(offsetPx = 0f, widthPx = width, velocityPx = 5_000f))

    @Test fun unmeasuredRowNeverAdds() =
        assertFalse(swipeReachesThreshold(offsetPx = 100f, widthPx = 0f, velocityPx = 5_000f))

    @Test fun hapticOncePerThresholdCrossing() {
        val gate = SwipeHapticGate()
        assertFalse(gate.shouldFire(reached = false))
        assertTrue(gate.shouldFire(reached = true))
        // Back below and over again without releasing: no second tick.
        assertFalse(gate.shouldFire(reached = false))
        assertFalse(gate.shouldFire(reached = true))
        assertFalse(gate.shouldFire(reached = true))
        // A fling commit after the tick already fired does not tick again.
        assertFalse(gate.shouldFire(reached = true))
        gate.reset()
        assertTrue(gate.shouldFire(reached = true))
    }

    @Test fun flingCommitTicksOnceWhenNothingFiredYet() {
        val gate = SwipeHapticGate()
        assertFalse(gate.shouldFire(reached = false))
        assertTrue(gate.fireOnce())
        assertFalse(gate.fireOnce())
    }
}
