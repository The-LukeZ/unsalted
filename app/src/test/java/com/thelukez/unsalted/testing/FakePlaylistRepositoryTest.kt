package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.repository.AddResult
import com.thelukez.unsalted.data.repository.CreateResult
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.PlaylistKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the fake to the behavior of the Room repository, since later ViewModel tests rely on it. */
class FakePlaylistRepositoryTest {
    private val repo = FakePlaylistRepository(MutableStateFlow(listOf(song(1), song(2), song(3))))

    @Test fun addReportsAddedAndAlreadyThere() = runTest {
        val key = (repo.create("A") as CreateResult.Created).key
        repo.add(key, listOf(1, 2))
        assertEquals(AddResult(added = 1, alreadyThere = 1), repo.add(key, listOf(2, 3)))
        assertEquals(listOf(1L, 2L, 3L), repo.songs(key).first().map { it.id })
    }

    @Test fun createRejectsDuplicateAndRenameAllowsOwnName() = runTest {
        val key = (repo.create("Rock") as CreateResult.Created).key
        assertEquals(CreateResult.Invalid(PlaylistNameError.Duplicate), repo.create(" rock "))
        assertEquals(null, repo.rename(key.id, "ROCK"))
    }

    @Test fun favoritesAreNewestFirstAndCounted() = runTest {
        repo.add(PlaylistKey.Favorites, listOf(1))
        repo.add(PlaylistKey.Favorites, listOf(2, 3))
        assertEquals(listOf(3L, 2L, 1L), repo.songs(PlaylistKey.Favorites).first().map { it.id })
        repo.remove(PlaylistKey.Favorites, listOf(3))
        assertEquals(listOf(2L, 1L), repo.songs(PlaylistKey.Favorites).first().map { it.id })
        assertEquals(
            listOf(
                PlaylistKey.AllSongs,
                PlaylistKey.Favorites,
                PlaylistKey.RecentlyAdded,
                PlaylistKey.MostPlayed,
                PlaylistKey.RecentlyPlayed,
            ),
            repo.builtIns.first().map { it.key },
        )
        assertEquals(listOf(3, 2), repo.builtIns.first().take(2).map { it.songCount })
    }

    @Test fun allSongsIsTheLibrary() = runTest {
        assertEquals(listOf(1L, 2L, 3L), repo.songs(PlaylistKey.AllSongs).first().map { it.id })
        assertEquals(3, repo.summary(PlaylistKey.AllSongs).first()?.songCount)
    }

    @Test(expected = IllegalArgumentException::class) fun addToAllSongsThrows() = runTest {
        repo.add(PlaylistKey.AllSongs, listOf(1))
    }

    @Test(expected = IllegalArgumentException::class) fun removeFromAllSongsThrows() = runTest {
        repo.remove(PlaylistKey.AllSongs, listOf(1))
    }

    @Test fun moveKeepsHiddenSlots() = runTest {
        val key = (repo.create("A") as CreateResult.Created).key
        repo.entries.value = mapOf(key.id to listOf(1L, 99L, 2L, 3L))
        repo.move(key, from = 0, to = 2)
        assertEquals(listOf(2L, 99L, 3L, 1L), repo.entries.value.getValue(key.id))
    }

    @Test(expected = IllegalArgumentException::class) fun addToAutomaticThrows() = runTest {
        repo.add(PlaylistKey.RecentlyAdded, listOf(1))
    }
}
