package com.thelukez.unsalted.ui.search

import com.thelukez.unsalted.domain.model.SearchResults
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakeLibraryRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.testing.MainDispatcherRule
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeLibraryRepository()
    private val player = FakePlayerConnection()
    private val favorites = FakeFavoritesRepository()

    private fun viewModel() = SearchViewModel(repo, favorites, player, main.dispatcher)

    private fun resultsOf(vararg ids: Long) = SearchResults.Empty.copy(songs = ids.map { song(it) })

    @Test fun latestQueryWins() = runTest(main.dispatcher) {
        val late = MutableSharedFlow<SearchResults>(replay = 1)
        repo.searchResults = { q -> if (q == "a") late else flowOf(resultsOf(2)) }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("a")
        advanceTimeBy(160)
        assertEquals(listOf("a"), repo.searchCalls)
        vm.onQueryChange("ab")
        advanceTimeBy(160)
        assertEquals(resultsOf(2), vm.uiState.value.results)
        late.tryEmit(resultsOf(1))
        runCurrent()
        assertEquals(resultsOf(2), vm.uiState.value.results)
        assertEquals("ab", vm.uiState.value.query)
    }

    @Test fun isSearchingUntilTheQueryResultsArrive() = runTest(main.dispatcher) {
        val pending = MutableSharedFlow<SearchResults>(replay = 1)
        repo.searchResults = { pending }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("a")
        advanceTimeBy(160)
        assertTrue(vm.uiState.value.isSearching)
        pending.tryEmit(resultsOf(1))
        runCurrent()
        assertFalse(vm.uiState.value.isSearching)
        assertEquals(resultsOf(1), vm.uiState.value.results)
    }

    @Test fun favoriteIdsReachTheState() = runTest(main.dispatcher) {
        favorites.ids.value = setOf(2L)
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()
        assertEquals(setOf(2L), vm.uiState.value.favoriteIds)
        favorites.toggle(5L)
        runCurrent()
        assertEquals(setOf(2L, 5L), vm.uiState.value.favoriteIds)
    }

    @Test fun blankQueryShowsHintNotResults() = runTest(main.dispatcher) {
        repo.searchResults = { flowOf(resultsOf(1)) }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("   ")
        advanceTimeBy(200)
        assertTrue(vm.uiState.value.isBlank)
        assertEquals(SearchResults.Empty, vm.uiState.value.results)
        assertEquals(emptyList<String>(), repo.searchCalls)
    }

    @Test fun clearingTheQueryDropsEarlierResults() = runTest(main.dispatcher) {
        repo.searchResults = { q -> flowOf(if (q.isBlank()) SearchResults.Empty else resultsOf(1)) }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("a")
        advanceTimeBy(200)
        assertEquals(resultsOf(1), vm.uiState.value.results)
        vm.onQueryChange("")
        runCurrent()
        assertTrue(vm.uiState.value.isBlank)
        assertEquals(SearchResults.Empty, vm.uiState.value.results)
    }

    @Test fun typingFastQueriesOnce() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("a")
        advanceTimeBy(40)
        vm.onQueryChange("ab")
        advanceTimeBy(40)
        vm.onQueryChange("abc")
        advanceTimeBy(200)
        assertEquals(listOf("abc"), repo.searchCalls)
    }

    @Test fun sameWordsDifferentSpacingQueryOnce() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("Beat It")
        advanceTimeBy(200)
        vm.onQueryChange("  beat   it ")
        advanceTimeBy(200)
        assertEquals(listOf("beat it"), repo.searchCalls)
    }

    @Test fun playSongQueuesTheSongResults() = runTest(main.dispatcher) {
        repo.searchResults = { flowOf(resultsOf(1, 2, 3)) }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("a")
        advanceTimeBy(200)
        vm.playSong(song(2))
        assertEquals(listOf(1L, 2L, 3L), player.lastPlay?.songs?.map { it.id })
        assertEquals(1, player.lastPlay?.startIndex)
    }

    @Test fun playSongIgnoresASongThatLeftTheResults() = runTest(main.dispatcher) {
        repo.searchResults = { flowOf(resultsOf(1)) }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onQueryChange("a")
        advanceTimeBy(200)
        vm.playSong(song(9))
        assertNull(player.lastPlay)
    }

    @Test fun playSongsAndAddToQueueIgnoreEmptyLists() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.playSongs(emptyList())
        vm.addToQueue(emptyList())
        assertNull(player.lastPlay)
        assertNull(player.lastAddToQueue)
        vm.playSongs(listOf(song(1), song(2)))
        vm.addToQueue(listOf(song(3)))
        assertEquals(0, player.lastPlay?.startIndex)
        assertEquals(listOf(3L), player.lastAddToQueue?.map { it.id })
    }
}
