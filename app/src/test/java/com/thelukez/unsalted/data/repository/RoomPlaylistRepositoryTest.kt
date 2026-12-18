package com.thelukez.unsalted.data.repository

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.db.FavoriteDao
import com.thelukez.unsalted.data.db.FavoriteEntity
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.AUTO_PLAYLIST_LIMIT
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.testing.songEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomPlaylistRepositoryTest {
    private lateinit var db: UnsaltedDatabase
    private lateinit var songDao: SongDao
    private lateinit var favoriteDao: FavoriteDao
    private lateinit var repo: PlaylistRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        songDao = db.songDao()
        favoriteDao = db.favoriteDao()
        repo = RoomPlaylistRepository(db.playlistDao(), favoriteDao, songDao)
    }

    @After fun tearDown() = db.close()

    private suspend fun insertSongs(vararg ids: Long) =
        songDao.applySync(ids.map { songEntity(it) }, emptyList())

    private suspend fun newUser(name: String = "A") = (repo.create(name) as CreateResult.Created).key

    @Test fun addReportsAddedAndAlreadyThere() = runTest {
        val key = newUser()
        repo.add(key, listOf(1, 2))
        assertEquals(AddResult(added = 1, alreadyThere = 1), repo.add(key, listOf(2, 3)))
    }

    @Test fun repeatsInsideOneAddCountOnce() = runTest {
        val key = newUser()
        assertEquals(AddResult(added = 2, alreadyThere = 0), repo.add(key, listOf(1, 1, 2)))
    }

    @Test fun createRejectsDuplicate() = runTest {
        repo.create("Rock")
        assertEquals(CreateResult.Invalid(PlaylistNameError.Duplicate), repo.create("rock"))
    }

    @Test fun createWithSongsFillsThePlaylist() = runTest {
        insertSongs(1, 2, 3)
        val key = (repo.create("Mix", listOf(3, 1, 3)) as CreateResult.Created).key
        assertEquals(listOf(3L, 1L), repo.songs(key).first().map { it.id })
    }

    @Test fun invalidCreateWithSongsWritesNothing() = runTest {
        insertSongs(1)
        val key = newUser("Mix")
        assertEquals(CreateResult.Invalid(PlaylistNameError.Duplicate), repo.create("mix", listOf(1)))
        assertEquals(listOf("Mix"), repo.userPlaylists.first().map { it.name })
        assertEquals(emptyList<Long>(), repo.songs(key).first().map { it.id })
    }

    @Test fun createTrimsName() = runTest {
        val key = newUser("  Road trip ")
        assertEquals("Road trip", repo.summary(key).first()?.name)
    }

    @Test fun renameChecksNameButAllowsOwnName() = runTest {
        val rock = newUser("Rock")
        val pop = newUser("Pop")
        assertEquals(PlaylistNameError.Duplicate, repo.rename(pop.id, " ROCK "))
        assertEquals(PlaylistNameError.Blank, repo.rename(pop.id, " "))
        assertNull(repo.rename(rock.id, "ROCK"))
        assertEquals("ROCK", repo.summary(rock).first()?.name)
        assertEquals("Pop", repo.summary(pop).first()?.name)
    }

    @Test fun deleteRemovesPlaylist() = runTest {
        val key = newUser()
        repo.delete(key.id)
        assertNull(repo.summary(key).first())
        assertEquals(emptyList<PlaylistSummary>(), repo.userPlaylists.first())
    }

    @Test fun userPlaylistSummaryAndSongsFollowEntries() = runTest {
        insertSongs(1, 2, 3)
        val key = newUser("Mix")
        repo.add(key, listOf(3, 1))
        repo.remove(key, listOf(9, 1))
        assertEquals(listOf(3L), repo.songs(key).first().map { it.id })
        val summary = repo.userPlaylists.first().single()
        assertEquals(PlaylistSummary(key, "Mix", 1, coverAlbumId = 1, createdAtMs = summary.createdAtMs), summary)
    }

    @Test fun moveReordersSongs() = runTest {
        insertSongs(1, 2, 3)
        val key = newUser()
        repo.add(key, listOf(1, 2, 3))
        repo.move(key, from = 0, to = 2)
        assertEquals(listOf(2L, 3L, 1L), repo.songs(key).first().map { it.id })
    }

    @Test fun addToFavoritesHeartsAndRemoveUnhearts() = runTest {
        assertEquals(AddResult(added = 1, alreadyThere = 0), repo.add(PlaylistKey.Favorites, listOf(1)))
        assertEquals(listOf(1L), favoriteDao.observeIds().first())
        assertEquals(AddResult(added = 1, alreadyThere = 1), repo.add(PlaylistKey.Favorites, listOf(1, 2)))
        repo.remove(PlaylistKey.Favorites, listOf(1))
        assertEquals(listOf(2L), favoriteDao.observeIds().first())
    }

    @Test fun favoritesListNewestFirstAndHidesMissingSongs() = runTest {
        insertSongs(1, 2)
        favoriteDao.insert(FavoriteEntity(1, addedAtMs = 10))
        favoriteDao.insert(FavoriteEntity(99, addedAtMs = 20))
        favoriteDao.insert(FavoriteEntity(2, addedAtMs = 30))
        assertEquals(listOf(2L, 1L), repo.songs(PlaylistKey.Favorites).first().map { it.id })
        val summary = repo.summary(PlaylistKey.Favorites).first()!!
        assertEquals(2, summary.songCount)
        assertNull(summary.name)
        assertEquals(0L, summary.createdAtMs)
    }

    @Test fun builtInsInFixedOrderWithVisibleCounts() = runTest {
        insertSongs(1, 2)
        favoriteDao.insert(FavoriteEntity(1, addedAtMs = 10))
        favoriteDao.insert(FavoriteEntity(99, addedAtMs = 20))
        val builtIns = repo.builtIns.first()
        assertEquals(
            listOf(
                PlaylistKey.AllSongs,
                PlaylistKey.Favorites,
                PlaylistKey.RecentlyAdded,
                PlaylistKey.MostPlayed,
                PlaylistKey.RecentlyPlayed,
            ),
            builtIns.map { it.key },
        )
        assertEquals(listOf(2, 1, 2, 0, 0), builtIns.map { it.songCount })
    }

    @Test fun allSongsSummaryCountsTheLibraryAndUsesTheFirstTitleCover() = runTest {
        songDao.applySync(
            listOf(songEntity(1, title = "Beta", albumId = 10), songEntity(2, title = "Alpha", albumId = 20)),
            emptyList(),
        )
        val allSongs = repo.builtIns.first().first()
        assertEquals(PlaylistKey.AllSongs, allSongs.key)
        assertEquals(2, allSongs.songCount)
        assertEquals(20L, allSongs.coverAlbumId)
        assertEquals(allSongs, repo.summary(PlaylistKey.AllSongs).first())
    }

    @Test fun allSongsHoldsTheWholeLibraryUncapped() = runTest {
        songDao.applySync((1L..(AUTO_PLAYLIST_LIMIT + 5L)).map { songEntity(it) }, emptyList())
        assertEquals(AUTO_PLAYLIST_LIMIT + 5, repo.songs(PlaylistKey.AllSongs).first().size)
        val summary = repo.summary(PlaylistKey.AllSongs).first()!!
        assertEquals(AUTO_PLAYLIST_LIMIT + 5, summary.songCount)
        assertNull(summary.name)
    }

    @Test(expected = IllegalArgumentException::class) fun addToAllSongsThrows() = runTest {
        insertSongs(1)
        repo.add(PlaylistKey.AllSongs, listOf(1))
    }

    @Test(expected = IllegalArgumentException::class) fun removeFromAllSongsThrows() = runTest {
        insertSongs(1)
        repo.remove(PlaylistKey.AllSongs, listOf(1))
    }

    @Test fun recentlyAddedIsCappedAtLimit() = runTest {
        songDao.applySync((1L..(AUTO_PLAYLIST_LIMIT + 5L)).map { songEntity(it) }, emptyList())
        assertEquals(AUTO_PLAYLIST_LIMIT, repo.songs(PlaylistKey.RecentlyAdded).first().size)
        assertEquals(AUTO_PLAYLIST_LIMIT, repo.summary(PlaylistKey.RecentlyAdded).first()?.songCount)
    }

    @Test(expected = IllegalArgumentException::class) fun addToAutomaticThrows() = runTest {
        repo.add(PlaylistKey.MostPlayed, listOf(1))
    }

    @Test(expected = IllegalArgumentException::class) fun removeFromAutomaticThrows() = runTest {
        repo.remove(PlaylistKey.RecentlyAdded, listOf(1))
    }
}
