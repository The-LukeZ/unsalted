package com.thelukez.unsalted.ui.player

import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.playback.QueueEntry
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private fun item(id: Long) = QueueItem(
    songId = id, title = "Song $id", artist = "Artist", album = "Album",
    albumId = 1, artistKey = "artist", durationMs = 180_000,
)

@OptIn(ExperimentalCoroutinesApi::class)
class QueueViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val conn = FakePlayerConnection()
    private val favorites = FakeFavoritesRepository()

    private fun viewModel() = QueueViewModel(conn, favorites)

    @Test fun moveMapsPositionsToPlayerIndices() = runTest(main.dispatcher) {
        conn.queueFlow.value = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(2)), QueueEntry(2, item(3)))
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.move(0, 2)
        assertEquals(listOf(0 to 2), conn.moves)
    }

    @Test fun moveInPlayOrderUsesPlayerIndices() = runTest(main.dispatcher) {
        // Items that are not library songs are skipped in the list, so positions and player indices differ.
        conn.queueFlow.value = listOf(QueueEntry(3, item(1)), QueueEntry(0, item(2)), QueueEntry(7, item(3)))
        conn.stateFlow.value = conn.stateFlow.value.copy(playMode = PlayMode(shuffle = true))
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.move(2, 1)
        assertEquals(listOf(7 to 0), conn.playOrderMoves)
        assertTrue(conn.moves.isEmpty())
    }

    @Test fun unshuffledMoveGoesToTheMediaItemList() = runTest(main.dispatcher) {
        conn.queueFlow.value = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(2)), QueueEntry(2, item(3)))
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.move(2, 0)
        assertEquals(listOf(2 to 0), conn.moves)
        assertTrue(conn.playOrderMoves.isEmpty())
    }

    @Test fun shuffledMoveWithBadPositionsOrSamePositionIsIgnored() = runTest(main.dispatcher) {
        conn.queueFlow.value = listOf(QueueEntry(3, item(1)), QueueEntry(0, item(2)))
        conn.stateFlow.value = conn.stateFlow.value.copy(playMode = PlayMode(shuffle = true))
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.move(0, 0)
        vm.move(0, 5)
        vm.move(-1, 1)
        assertTrue(conn.playOrderMoves.isEmpty())
    }

    @Test fun removeUsesPlayerIndex() = runTest(main.dispatcher) {
        val shuffled = listOf(QueueEntry(3, item(1)), QueueEntry(0, item(2)))
        conn.queueFlow.value = shuffled
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.remove(shuffled[0])
        assertEquals(listOf(3), conn.removed)
    }

    @Test fun secondRemoveUsesFreshIndex() = runTest(main.dispatcher) {
        val queue = listOf(
            QueueEntry(0, item(1)),
            QueueEntry(1, item(2)),
            QueueEntry(2, item(3)),
            QueueEntry(3, item(4)),
        )
        conn.queueFlow.value = queue
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        // Song 2 and Song 4 go, with the player not yet reporting the first removal: Song 4 sits at 2 by then.
        vm.remove(queue[1])
        vm.remove(queue[3])
        assertEquals(listOf(1, 2), conn.removed)
    }

    @Test fun secondRemoveFindsTheItemByIdInTheUpdatedQueue() = runTest(main.dispatcher) {
        val queue = listOf(
            QueueEntry(0, item(1)),
            QueueEntry(1, item(2)),
            QueueEntry(2, item(3)),
            QueueEntry(3, item(4)),
        )
        conn.queueFlow.value = queue
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.remove(queue[1])
        // The player reports the first removal; the screen's row for Song 4 still carries index 3.
        conn.queueFlow.value = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(3)), QueueEntry(2, item(4)))
        advanceUntilIdle()
        vm.remove(queue[3])
        assertEquals(listOf(1, 2), conn.removed)
    }

    @Test fun removingAnEarlierRowAfterALaterOneNeedsNoShift() = runTest(main.dispatcher) {
        val queue = listOf(
            QueueEntry(0, item(1)),
            QueueEntry(1, item(2)),
            QueueEntry(2, item(3)),
            QueueEntry(3, item(4)),
        )
        conn.queueFlow.value = queue
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.remove(queue[3])
        vm.remove(queue[1])
        assertEquals(listOf(3, 1), conn.removed)
    }

    @Test fun removingTheSameRowTwiceSendsOnce() = runTest(main.dispatcher) {
        val queue = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(2)))
        conn.queueFlow.value = queue
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.remove(queue[1])
        vm.remove(queue[1])
        assertEquals(listOf(1), conn.removed)
    }

    @Test fun removeOfAnItemThatIsGoneIsIgnored() = runTest(main.dispatcher) {
        conn.queueFlow.value = listOf(QueueEntry(0, item(1)))
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.remove(QueueEntry(4, item(9)))
        assertTrue(conn.removed.isEmpty())
    }

    @Test fun playUsesPlayerIndex() = runTest(main.dispatcher) {
        val entry = QueueEntry(5, item(1))
        viewModel().play(entry)
        assertEquals(listOf(5), conn.played)
    }

    @Test fun uiStateTracksQueueAndCurrentIndex() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        conn.queueFlow.value = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(2)))
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(2), currentIndex = 1)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.entries.size)
        assertEquals(1, vm.uiState.value.currentIndex)
    }

    @Test fun uiStateStaysCurrentWhileNobodyCollects() = runTest(main.dispatcher) {
        conn.queueFlow.value = listOf(QueueEntry(0, item(1)), QueueEntry(1, item(2)))
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(1), currentIndex = 0)
        val vm = viewModel()
        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        collector.cancel()
        // Longer than the old 5 s stop timeout: the screen is closed, the player moves on.
        advanceTimeBy(10_000)
        conn.stateFlow.value = conn.stateFlow.value.copy(current = item(2), currentIndex = 1)
        advanceUntilIdle()
        // The queue screen reads this value when it opens to scroll to the playing item.
        assertEquals(1, vm.uiState.value.currentIndex)
    }

    @Test fun stateCarriesFavoritesAndUpdatesLive() = runTest(main.dispatcher) {
        favorites.ids.value = setOf(2L)
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(setOf(2L), vm.uiState.value.favoriteIds)
        favorites.toggle(3)
        advanceUntilIdle()
        assertEquals(setOf(2L, 3L), vm.uiState.value.favoriteIds)
        favorites.toggle(2)
        advanceUntilIdle()
        assertEquals(setOf(3L), vm.uiState.value.favoriteIds)
    }
}
