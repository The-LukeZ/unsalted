package com.thelukez.unsalted.data.db

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedQueueDaoTest {
    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: SavedQueueDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.savedQueueDao()
    }

    @After fun tearDown() = db.close()

    private fun playback(
        currentIndex: Int = 0,
        positionMs: Long = 0,
        shuffle: Boolean = false,
        repeatMode: Int = 0,
        savedAtMs: Long = 1,
    ) = SavedPlaybackEntity(
        currentIndex = currentIndex,
        positionMs = positionMs,
        shuffle = shuffle,
        repeatMode = repeatMode,
        savedAtMs = savedAtMs,
    )

    @Test fun replaceThenLoadKeepsOrderAndFlags() = runTest {
        val items = listOf(
            SavedQueueItemEntity(queueIndex = 2, songId = 30, userQueued = false, shuffleRank = 1),
            SavedQueueItemEntity(queueIndex = 0, songId = 10, userQueued = false, shuffleRank = 2),
            SavedQueueItemEntity(queueIndex = 1, songId = 20, userQueued = true, shuffleRank = 0),
        )
        dao.replace(playback(currentIndex = 1, shuffle = true), items)

        assertEquals(items.sortedBy { it.queueIndex }, dao.items())
        assertEquals(listOf(10L, 20L, 30L), dao.items().map { it.songId })
        assertEquals(listOf(false, true, false), dao.items().map { it.userQueued })
        assertEquals(listOf(2, 0, 1), dao.items().map { it.shuffleRank })
        assertEquals(1, dao.playback()?.currentIndex)
    }

    @Test fun replaceOverwritesOldQueue() = runTest {
        dao.replace(playback(), (0 until 5).map { SavedQueueItemEntity(it, 100L + it, false, -1) })
        dao.replace(playback(), (0 until 2).map { SavedQueueItemEntity(it, 200L + it, false, -1) })

        assertEquals(2, dao.items().size)
        assertEquals(listOf(200L, 201L), dao.items().map { it.songId })
    }

    @Test fun updatePositionTouchesOnlyPosition() = runTest {
        dao.replace(playback(currentIndex = 0, shuffle = true, repeatMode = 2, savedAtMs = 1), emptyList())

        dao.updatePosition(currentIndex = 3, positionMs = 42_000, nowMs = 99)

        assertEquals(playback(currentIndex = 3, positionMs = 42_000, shuffle = true, repeatMode = 2, savedAtMs = 99), dao.playback())
    }

    @Test fun updatePositionWithoutRowIsNoOp() = runTest {
        dao.updatePosition(currentIndex = 1, positionMs = 5, nowMs = 9)

        assertNull(dao.playback())
    }

    @Test fun snapshotReturnsPlaybackAndItemsTogether() = runTest {
        val items = listOf(
            SavedQueueItemEntity(0, 10, false, -1),
            SavedQueueItemEntity(1, 20, true, -1),
        )
        dao.replace(playback(currentIndex = 1, positionMs = 7), items)

        val snapshot = dao.snapshot()

        assertEquals(playback(currentIndex = 1, positionMs = 7), snapshot.playback)
        assertEquals(items, snapshot.items)
    }

    @Test fun snapshotOfEmptyDatabaseHasNothing() = runTest {
        val snapshot = dao.snapshot()

        assertNull(snapshot.playback)
        assertEquals(emptyList<SavedQueueItemEntity>(), snapshot.items)
    }

    @Test fun clearRemovesBoth() = runTest {
        dao.replace(playback(), listOf(SavedQueueItemEntity(0, 1, false, -1)))

        dao.clear()

        assertNull(dao.playback())
        assertEquals(emptyList<SavedQueueItemEntity>(), dao.items())
    }
}
