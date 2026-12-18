package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.testing.FakeFavoritesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ToggleOrLogTest {
    @Test fun togglesWhenItWorks() = runTest {
        val favorites = FakeFavoritesRepository()
        favorites.toggleOrLog(3)
        assertEquals(setOf(3L), favorites.ids.value)
    }

    @Test fun logsAndSwallowsAFailure() = runTest {
        val favorites = FakeFavoritesRepository().apply { failure = IllegalStateException("disk full") }
        favorites.toggleOrLog(3)
        assertTrue(favorites.ids.value.isEmpty())
    }

    @Test fun cancellationStillPropagates() = runTest {
        val favorites = FakeFavoritesRepository().apply { failure = CancellationException("cancelled") }
        try {
            favorites.toggleOrLog(3)
            fail("expected CancellationException")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
    }
}
