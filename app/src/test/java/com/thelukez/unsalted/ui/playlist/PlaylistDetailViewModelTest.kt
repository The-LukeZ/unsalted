package com.thelukez.unsalted.ui.playlist

import com.thelukez.unsalted.data.repository.CreateResult
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.sort.SongSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.testing.FakePlaylistRepository
import com.thelukez.unsalted.testing.InMemoryPreferencesDataStore
import com.thelukez.unsalted.testing.MainDispatcherRule
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

// Robolectric for android.util.Log, which the failed-move path writes to.
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakePlaylistRepository(MutableStateFlow(listOf(song(1, durationMs = 1_000), song(2, durationMs = 2_500), song(3))))
    private val player = FakePlayerConnection()
    private val settings = SettingsRepository(InMemoryPreferencesDataStore())

    private fun TestScope.vm(key: PlaylistKey): PlaylistDetailViewModel {
        val vm = PlaylistDetailViewModel(key, repo, player, FakeFavoritesRepository(), settings, main.dispatcher)
        backgroundScope.launch { vm.uiState.collect {} }
        settle()
        return vm
    }

    /** Runs viewModelScope work and the background collectors, which `advanceUntilIdle` alone skips. */
    private fun TestScope.settle() {
        advanceUntilIdle()
        runCurrent()
    }

    private suspend fun createPlaylist(name: String, songIds: List<Long> = emptyList()): PlaylistKey.User {
        val key = (repo.create(name) as CreateResult.Created).key
        repo.add(key, songIds)
        return key
    }

    @Test fun automaticPlaylistIsReadOnly() = runTest(main.dispatcher) {
        val s = vm(PlaylistKey.MostPlayed).uiState.first { it.summary != null }
        assertFalse(s.canRemove)
        assertFalse(s.canReorder)
        assertFalse(s.isUser)
    }

    @Test fun allSongsIsReadOnlyAndSortable() = runTest(main.dispatcher) {
        val s = vm(PlaylistKey.AllSongs).uiState.first { it.summary != null }
        assertFalse(s.canRemove)
        assertFalse(s.canReorder)
        assertFalse(s.isUser)
        assertEquals(SortOrder(SongSortField.Title), s.sort)
        assertEquals(3, s.summary?.songCount)
        assertEquals(listOf(1L, 2L, 3L), s.songs.map(Song::id))
    }

    @Test fun allSongsFollowsTheStoredSongSort() = runTest(main.dispatcher) {
        settings.setSongSort(SortOrder(SongSortField.Duration, descending = true))
        val s = vm(PlaylistKey.AllSongs).uiState.value
        assertEquals(listOf(3L, 2L, 1L), s.songs.map(Song::id))
        assertEquals(SortOrder(SongSortField.Duration, descending = true), s.sort)
    }

    @Test fun allSongsSortChangeIsStoredAndQueuesTheSortedList() = runTest(main.dispatcher) {
        val vm = vm(PlaylistKey.AllSongs)
        vm.setSort(SortOrder(SongSortField.Duration, descending = true))
        settle()
        assertEquals(SortOrder(SongSortField.Duration, descending = true), settings.songSort.first())
        assertEquals(listOf(3L, 2L, 1L), vm.uiState.value.songs.map(Song::id))
        vm.playSong(song(2, durationMs = 2_500))
        assertEquals(listOf(3L, 2L, 1L) to 1, player.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun allSongsIgnoresRenameDeleteRemoveAndMove() = runTest(main.dispatcher) {
        val vm = vm(PlaylistKey.AllSongs)
        var closedCount = 0
        backgroundScope.launch { vm.closed.collect { closedCount++ } }
        assertNull(vm.rename("Mine"))
        vm.delete()
        vm.remove(listOf(1))
        vm.move(0, 2)
        settle()
        assertEquals(0, closedCount)
        assertNull(vm.uiState.value.summary?.name)
        assertEquals(listOf(1L, 2L, 3L), vm.uiState.value.songs.map(Song::id))
        assertTrue(repo.names.value.isEmpty())
    }

    @Test fun otherPlaylistsKeepTheirOrderAndHaveNoSort() = runTest(main.dispatcher) {
        settings.setSongSort(SortOrder(SongSortField.Duration, descending = true))
        val s = vm(createPlaylist("Mix", listOf(1, 3, 2))).uiState.value
        assertEquals(listOf(1L, 3L, 2L), s.songs.map(Song::id))
        assertNull(s.sort)
    }

    @Test fun favoritesCanRemoveButNotReorder() = runTest(main.dispatcher) {
        val s = vm(PlaylistKey.Favorites).uiState.first { it.summary != null }
        assertTrue(s.canRemove)
        assertFalse(s.canReorder)
        assertFalse(s.isUser)
    }

    @Test fun userPlaylistCanRemoveAndReorder() = runTest(main.dispatcher) {
        val s = vm(createPlaylist("Mix")).uiState.first { it.summary != null }
        assertTrue(s.canRemove)
        assertTrue(s.canReorder)
        assertTrue(s.isUser)
    }

    @Test fun removeOnFavoritesUnhearts() = runTest(main.dispatcher) {
        repo.favoriteIds.value = listOf(1, 2)
        val vm = vm(PlaylistKey.Favorites)
        assertEquals(listOf(1L, 2L), vm.uiState.value.songs.map(Song::id))
        vm.remove(listOf(1))
        settle()
        assertEquals(listOf(2L), vm.uiState.value.songs.map(Song::id))
        assertEquals(listOf(2L), repo.favoriteIds.value)
    }

    @Test fun removeOnAutomaticPlaylistDoesNothing() = runTest(main.dispatcher) {
        repo.mostPlayedIds.value = listOf(1, 2)
        val vm = vm(PlaylistKey.MostPlayed)
        vm.remove(listOf(1))
        settle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.songs.map(Song::id))
    }

    @Test fun removeOnUserPlaylistKeepsOtherSongs() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2, 3)))
        vm.remove(listOf(2))
        settle()
        assertEquals(listOf(1L, 3L), vm.uiState.value.songs.map(Song::id))
    }

    @Test fun moveReordersAUserPlaylist() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2, 3)))
        vm.move(0, 2)
        settle()
        assertEquals(listOf(2L, 3L, 1L), vm.uiState.value.songs.map(Song::id))
    }

    @Test fun failedMoveShowsErrorInsteadOfCrash() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2, 3)))
        var failures = 0
        backgroundScope.launch { vm.moveFailed.collect { failures++ } }
        repo.moveError = IOException("disk full")
        vm.move(0, 2)
        settle()
        assertEquals(1, failures)
        // The list shows what is saved again.
        assertEquals(listOf(1L, 2L, 3L), vm.uiState.value.songs.map(Song::id))
    }

    @Test fun queuedMoveIsSkippedAfterAnEarlierSaveFailed() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2, 3)))
        val gate = CompletableDeferred<Unit>()
        repo.moveGate = gate
        repo.moveError = IOException("disk full")
        // The second drag is made on the list the first one produced ([2, 3, 1]).
        vm.move(0, 2)
        settle()
        vm.move(0, 1)
        settle()
        gate.complete(Unit)
        settle()
        // The first save failed; the second must not run on the saved [1, 2, 3] and make up an order.
        assertEquals(listOf(1L, 2L, 3L), repo.entries.value.getValue(1L))
        assertEquals(listOf(1L, 2L, 3L), vm.uiState.value.songs.map(Song::id))
    }

    @Test fun movedListShowsAtOnceBeforeTheSaveLands() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2, 3)))
        val gate = CompletableDeferred<Unit>()
        repo.moveGate = gate
        vm.move(0, 2)
        settle()
        assertEquals(listOf(2L, 3L, 1L), vm.uiState.value.songs.map(Song::id))
        assertEquals(listOf(1L, 2L, 3L), repo.entries.value.getValue(1L))
        gate.complete(Unit)
        settle()
        assertEquals(listOf(2L, 3L, 1L), vm.uiState.value.songs.map(Song::id))
        assertEquals(listOf(2L, 3L, 1L), repo.entries.value.getValue(1L))
    }

    @Test fun secondDragBeforeSaveIsKept() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2, 3)))
        val gate = CompletableDeferred<Unit>()
        repo.moveGate = gate
        // Both drags happen before Room has saved the first one; the second is made on the list the first produced.
        vm.move(0, 2)
        settle()
        vm.move(0, 1)
        settle()
        assertEquals(listOf(3L, 2L, 1L), vm.uiState.value.songs.map(Song::id))
        gate.complete(Unit)
        settle()
        assertEquals(listOf(3L, 2L, 1L), vm.uiState.value.songs.map(Song::id))
        assertEquals(listOf(3L, 2L, 1L), repo.entries.value.getValue(1L))
    }

    @Test fun moveOnFavoritesDoesNothing() = runTest(main.dispatcher) {
        repo.favoriteIds.value = listOf(1, 2)
        val vm = vm(PlaylistKey.Favorites)
        vm.move(0, 1)
        settle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.songs.map(Song::id))
    }

    @Test fun deleteEmitsClosed() = runTest(main.dispatcher) {
        val key = createPlaylist("Mix", listOf(1))
        val vm = vm(key)
        var closedCount = 0
        backgroundScope.launch { vm.closed.collect { closedCount++ } }
        settle()
        assertEquals(0, closedCount)
        vm.delete()
        settle()
        assertEquals(1, closedCount)
        assertFalse(key.id in repo.names.value)
    }

    @Test fun playlistDeletedElsewhereEmitsClosed() = runTest(main.dispatcher) {
        val key = createPlaylist("Mix")
        val vm = vm(key)
        var closedCount = 0
        backgroundScope.launch { vm.closed.collect { closedCount++ } }
        settle()
        repo.delete(key.id)
        settle()
        assertEquals(1, closedCount)
    }

    @Test fun closedEventIsKeptUntilSomeoneCollects() = runTest(main.dispatcher) {
        val key = createPlaylist("Mix")
        val vm = vm(key)
        vm.delete()
        settle()
        assertEquals(Unit, vm.closed.first())
    }

    @Test fun builtInPlaylistNeverCloses() = runTest(main.dispatcher) {
        val vm = vm(PlaylistKey.Favorites)
        var closedCount = 0
        backgroundScope.launch { vm.closed.collect { closedCount++ } }
        settle()
        assertEquals(0, closedCount)
    }

    @Test fun totalDurationSumsVisibleSongs() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2)))
        assertEquals(3_500L, vm.uiState.value.totalDurationMs)
    }

    @Test fun totalDurationIgnoresSongsMissingFromTheLibrary() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2)))
        repo.library.value = repo.library.value.filter { it.id != 2L }
        settle()
        assertEquals(1_000L, vm.uiState.value.totalDurationMs)
    }

    @Test fun renameReportsErrorsAndKeepsTheName() = runTest(main.dispatcher) {
        createPlaylist("Taken")
        val key = createPlaylist("Mix")
        val vm = vm(key)
        assertEquals(PlaylistNameError.Duplicate, vm.rename(" taken "))
        assertEquals(PlaylistNameError.Blank, vm.rename("  "))
        assertNull(vm.rename("Mix 2"))
        settle()
        assertEquals("Mix 2", vm.uiState.value.summary?.name)
    }

    @Test fun renameToOwnNameIsAllowed() = runTest(main.dispatcher) {
        assertNull(vm(createPlaylist("Mix")).rename("mix"))
    }

    @Test fun existingNamesListsEveryUserPlaylist() = runTest(main.dispatcher) {
        val key = createPlaylist("Mix")
        createPlaylist("Other")
        val vm = vm(key)
        assertEquals(mapOf(key.id to "Mix", 2L to "Other"), vm.uiState.value.existingNames)
    }

    @Test fun tappingASongQueuesTheWholePlaylistAndStartsThere() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(3, 1, 2)))
        vm.playSong(song(1))
        assertEquals(listOf(3L, 1L, 2L) to 1, player.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
    }

    @Test fun tappingASongThatLeftThePlaylistPlaysNothing() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1)))
        vm.playSong(song(2))
        assertNull(player.lastPlay)
    }

    @Test fun playAndShuffleUseTheWholePlaylist() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(2, 1)))
        vm.play()
        assertEquals(listOf(2L, 1L) to 0, player.lastPlay!!.let { it.songs.map(Song::id) to it.startIndex })
        vm.shuffle()
        assertEquals(listOf(2L, 1L), player.lastShuffle!!.map(Song::id))
    }

    @Test fun selectionActionsUseTheListGiven() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix", listOf(1, 2)))
        vm.playSongs(listOf(song(2), song(1)))
        assertEquals(listOf(2L, 1L), player.lastPlay!!.songs.map(Song::id))
        vm.addToQueue(listOf(song(1)))
        assertEquals(listOf(1L), player.lastAddToQueue!!.map(Song::id))
    }

    @Test fun emptySelectionPlaysAndQueuesNothing() = runTest(main.dispatcher) {
        val vm = vm(createPlaylist("Mix"))
        vm.playSongs(emptyList())
        vm.addToQueue(emptyList())
        assertNull(player.lastPlay)
        assertNull(player.lastAddToQueue)
    }
}
