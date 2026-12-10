package com.thelukez.lzmusic.data.db

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.lzmusic.testing.songEntity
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
    private lateinit var db: LZMusicDatabase
    private lateinit var dao: FavoriteDao
    private lateinit var songDao: SongDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LZMusicDatabase::class.java)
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

    @Test fun favoriteSurvivesSongDeletion() = runTest {
        songDao.applySync(listOf(songEntity(5)), emptyList())
        dao.toggle(5, 1)
        songDao.applySync(emptyList(), listOf(5))
        assertEquals(listOf(5L), dao.observeIds().first())
    }
}
