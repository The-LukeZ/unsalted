package com.thelukez.unsalted.data.mediastore

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DebouncedTriggerTest {
    private fun TestScope.trigger(action: suspend () -> Unit) =
        DebouncedTrigger(backgroundScope, 1_000, action).also { it.start() }

    @Test fun noChangeNoAction() = runTest {
        var runs = 0
        trigger { runs++ }
        advanceTimeBy(10_000)
        assertEquals(0, runs)
    }

    @Test fun burstOfChangesRunsOnce() = runTest {
        var runs = 0
        val t = trigger { runs++ }
        repeat(5) {
            t.notifyChanged()
            advanceTimeBy(400)
        }
        // Last change was 400 ms ago; still inside the debounce window.
        assertEquals(0, runs)
        advanceTimeBy(700)
        runCurrent()
        assertEquals(1, runs)
        advanceTimeBy(10_000)
        assertEquals(1, runs)
    }

    @Test fun actionWaitsFullDebounceAfterLastChange() = runTest {
        var runs = 0
        val t = trigger { runs++ }
        t.notifyChanged()
        advanceTimeBy(999)
        assertEquals(0, runs)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(1, runs)
    }

    @Test fun changeAfterSettleRunsAgain() = runTest {
        var runs = 0
        val t = trigger { runs++ }
        t.notifyChanged()
        advanceTimeBy(1_100)
        assertEquals(1, runs)
        t.notifyChanged()
        advanceTimeBy(1_100)
        assertEquals(2, runs)
    }

    @Test fun changesDuringRunCauseExactlyOneFollowUpAndNoOverlap() = runTest {
        var runs = 0
        var running = 0
        var maxRunning = 0
        val gate = CompletableDeferred<Unit>()
        val t = trigger {
            runs++
            running++
            maxRunning = maxOf(maxRunning, running)
            if (runs == 1) gate.await()
            running--
        }
        t.notifyChanged()
        advanceTimeBy(1_100)
        assertEquals(1, runs)
        // Several changes while the first run is blocked.
        repeat(4) { t.notifyChanged(); advanceTimeBy(300) }
        assertEquals(1, runs)
        gate.complete(Unit)
        runCurrent()
        // Follow-up is debounced again, not immediate.
        assertEquals(1, runs)
        advanceTimeBy(1_100)
        assertEquals(2, runs)
        advanceTimeBy(10_000)
        assertEquals(2, runs)
        assertEquals(1, maxRunning)
    }

    @Test fun failingActionDoesNotKillTheTrigger() = runTest {
        var runs = 0
        val t = trigger { runs++; if (runs == 1) error("boom") }
        t.notifyChanged()
        advanceTimeBy(1_100)
        t.notifyChanged()
        advanceTimeBy(1_100)
        assertEquals(2, runs)
    }
}
