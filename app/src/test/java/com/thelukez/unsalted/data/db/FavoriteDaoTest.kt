package com.thelukez.unsalted.data.db

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.testing.songEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FavoriteDaoTest {
    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: FavoriteDao
    private lateinit var songDao: SongDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.favoriteDao()
        songDao = db.songDao()
    }

    @After fun tearDown() = db.close()

    @Test fun toggleAddsThenRemoves() = runTest {
        assertTrue(dao.toggle(5, nowMs = 1))
        assertTrue(dao.observeIsFavorite(5).first())
        assertFalse(dao.toggle(5, nowMs = 2))
        assertFalse(dao.observeIsFavorite(5).first())
    }

    @Test fun addAllCountsOnlyNew() = runTest {
        dao.toggle(1, 1)
        assertEquals(1, dao.addAll(listOf(1, 2), nowMs = 2))
        assertEquals(listOf(1L, 2L), dao.observeIds().first())
    }

    @Test fun addAllIgnoresRepeatsInInput() = runTest {
        assertEquals(1, dao.addAll(listOf(3, 3), nowMs = 2))
    }

    @Test fun addAllKeepsExistingHeartTime() = runTest {
        songDao.applySync(listOf(songEntity(1), songEntity(2)), emptyList())
        dao.toggle(1, 1)
        dao.addAll(listOf(1, 2), nowMs = 9)
        // Song 1 keeps t=1, so the newer heart (song 2) comes first.
        assertEquals(listOf(2L, 1L), dao.observeFavoriteSongs().first().map { it.id })
    }

    @Test fun deleteAllRemovesOnlyGivenIds() = runTest {
        dao.addAll((1L..1200L).toList(), nowMs = 1)
        dao.deleteAll((2L..1200L).toList())
        assertEquals(listOf(1L), dao.observeIds().first())
    }

    @Test fun favoriteSongsNewestHeartFirst() = runTest {
        songDao.applySync(listOf(songEntity(1), songEntity(2)), emptyList())
        dao.toggle(1, 1)
        dao.toggle(2, 2)
        dao.toggle(99, 3) // song 99 is not in the library, so it stays hidden
        assertEquals(listOf(2L, 1L), dao.observeFavoriteSongs().first().map { it.id })
    }

    @Test fun favoriteSurvivesSongDeletion() = runTest {
        songDao.applySync(listOf(songEntity(5)), emptyList())
        dao.toggle(5, 1)
        songDao.applySync(emptyList(), listOf(5))
        assertEquals(listOf(5L), dao.observeIds().first())
    }
}
