package com.thelukez.unsalted.ui.playlist

import com.thelukez.unsalted.data.repository.AddResult
import com.thelukez.unsalted.data.repository.CreateResult
import com.thelukez.unsalted.data.repository.PlaylistRepository
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.testing.FakePlaylistRepository
import com.thelukez.unsalted.testing.MainDispatcherRule
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric for android.util.Log, which the failure path writes to.
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistPickerViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakePlaylistRepository(MutableStateFlow(listOf(song(1), song(2), song(3))))
    private val results = mutableListOf<PickResult>()

    private fun picker(repository: PlaylistRepository = repo) = PlaylistPickerViewModel(repository)

    @Test fun createAndAddAddsSongs() = runTest(main.dispatcher) {
        picker().createAndAdd("Mix", listOf(1, 2, 2)) { results += it }
        advanceUntilIdle()
        assertEquals(listOf(PickResult.Added("Mix", AddResult(added = 2, alreadyThere = 0))), results)
        assertEquals(listOf(1L, 2L), repo.songs(PlaylistKey.User(1)).first().map { it.id })
    }

    @Test fun duplicateNameAddsNothing() = runTest(main.dispatcher) {
        repo.create("Mix")
        picker().createAndAdd("mix", listOf(1)) { results += it }
        advanceUntilIdle()
        assertEquals(listOf(PickResult.InvalidName(PlaylistNameError.Duplicate)), results)
        assertEquals(emptyList<Long>(), repo.songs(PlaylistKey.User(1)).first().map { it.id })
    }

    @Test fun addReportsAddedAndAlreadyThere() = runTest(main.dispatcher) {
        val key = (repo.create("Mix") as CreateResult.Created).key
        repo.add(key, listOf(1))
        picker().add(key, "Mix", listOf(1, 2, 2, 3, 1)) { results += it }
        advanceUntilIdle()
        assertEquals(listOf(PickResult.Added("Mix", AddResult(added = 2, alreadyThere = 1))), results)
    }

    @Test fun addToFavoritesHeartsTheSongs() = runTest(main.dispatcher) {
        picker().add(PlaylistKey.Favorites, "Favorites", listOf(1, 2)) { results += it }
        advanceUntilIdle()
        assertEquals(listOf(PickResult.Added("Favorites", AddResult(2, 0))), results)
        assertEquals(setOf(1L, 2L), repo.songs(PlaylistKey.Favorites).first().map { it.id }.toSet())
    }

    @Test fun userPlaylistsAreSortedByNameIgnoringCase() = runTest(main.dispatcher) {
        repo.create("beta")
        repo.create("Alpha")
        repo.create("Gamma")
        val playlists = picker().userPlaylists.first { it.size == 3 }
        assertEquals(listOf("Alpha", "beta", "Gamma"), playlists.map { it.name })
    }

    @Test fun failedAddReportsAnErrorInsteadOfCrashing() = runTest(main.dispatcher) {
        val failing = object : PlaylistRepository by repo {
            override suspend fun add(key: PlaylistKey, songIds: List<Long>): AddResult =
                throw IllegalStateException("FOREIGN KEY constraint failed")
        }
        picker(failing).add(PlaylistKey.User(42), "Gone", listOf(1)) { results += it }
        advanceUntilIdle()
        assertEquals(listOf(PickResult.Failed), results)
    }

    @Test fun failedCreateReportsAnErrorInsteadOfCrashing() = runTest(main.dispatcher) {
        val failing = object : PlaylistRepository by repo {
            override suspend fun create(name: String, songIds: List<Long>): CreateResult =
                throw IllegalStateException("disk full")
        }
        picker(failing).createAndAdd("Mix", listOf(1)) { results += it }
        advanceUntilIdle()
        assertEquals(listOf(PickResult.Failed), results)
    }

    @Test fun createAndAddSurvivesCallerCancellation() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val slow = object : PlaylistRepository by repo {
            override suspend fun create(name: String, songIds: List<Long>): CreateResult {
                gate.await()
                return repo.create(name, songIds)
            }
        }
        val vm = picker(slow)
        // The screen that asked (e.g. a sheet that closes at once) goes away while the write is running.
        val caller = CoroutineScope(main.dispatcher + Job())
        caller.launch { vm.createAndAdd("Mix", listOf(1, 2)) { results += it } }
        advanceUntilIdle()
        caller.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(PickResult.Added("Mix", AddResult(added = 2, alreadyThere = 0))), results)
        assertEquals(listOf(1L, 2L), repo.songs(PlaylistKey.User(1)).first().map { it.id })
        assertTrue(repo.names.value.values.single() == "Mix")
    }
}
