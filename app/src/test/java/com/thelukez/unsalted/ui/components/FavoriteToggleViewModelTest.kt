package com.thelukez.unsalted.ui.components

import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FavoriteToggleViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val favorites = FakeFavoritesRepository()

    @Test fun toggleAddsThenRemovesTheSong() = runTest(main.dispatcher) {
        val vm = FavoriteToggleViewModel(favorites)

        vm.toggle(5)
        advanceUntilIdle()
        assertEquals(setOf(5L), favorites.ids.value)

        vm.toggle(5)
        advanceUntilIdle()
        assertEquals(emptySet<Long>(), favorites.ids.value)
    }

    @Test fun failureIsLoggedNotThrown() = runTest(main.dispatcher) {
        val vm = FavoriteToggleViewModel(favorites)
        favorites.failure = IllegalStateException("disk full")

        vm.toggle(5)
        advanceUntilIdle()

        assertEquals(emptySet<Long>(), favorites.ids.value)
    }
}
