package com.thelukez.unsalted.data.repository

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SavedQueue
import com.thelukez.unsalted.domain.playback.SavedQueueItem
import com.thelukez.unsalted.testing.songEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RoomPlaybackStateRepositoryTest {
    private lateinit var db: UnsaltedDatabase
    private lateinit var repo: PlaybackStateRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RoomPlaybackStateRepository(db.savedQueueDao(), db.songDao(), UnconfinedTestDispatcher())
    }

    @After fun tearDown() = db.close()

    private suspend fun insertSongs(vararg ids: Long, durationMs: Long = 180_000) =
        db.songDao().applySync(ids.map { songEntity(it, durationMs = durationMs) }, emptyList())

    private fun queue(
        ids: List<Long>,
        currentIndex: Int = 0,
        positionMs: Long = 0,
        shuffleOrder: List<Int> = emptyList(),
        playMode: PlayMode = PlayMode(),
    ) = SavedQueue(ids.map { SavedQueueItem(it, false) }, shuffleOrder, currentIndex, positionMs, playMode)

    @Test fun saveThenLoadRoundTrips() = runTest {
        insertSongs(10, 20, 30)
        val saved = SavedQueue(
            items = listOf(SavedQueueItem(10, false), SavedQueueItem(20, true), SavedQueueItem(30, false)),
            shuffleOrder = listOf(2, 0, 1),
            currentIndex = 2,
            positionMs = 42_000,
            playMode = PlayMode(shuffle = true, repeat = RepeatMode.One),
        )
        repo.save(saved)

        val loaded = repo.loadRestorable()
        assertNotNull(loaded)
        assertEquals(saved, loaded!!.queue)
        assertEquals(listOf(10L, 20L, 30L), loaded.songs.map { it.id })
    }

    @Test fun loadDropsSongsMissingFromRoom() = runTest {
        insertSongs(1, 3)
        repo.save(queue(listOf(1, 2, 3), currentIndex = 2, positionMs = 5_000))

        val loaded = repo.loadRestorable()!!
        assertEquals(listOf(1L, 3L), loaded.queue.items.map { it.songId })
        assertEquals(listOf(1L, 3L), loaded.songs.map { it.id })
        assertEquals(1, loaded.queue.currentIndex)
        assertEquals(5_000L, loaded.queue.positionMs)
    }

    @Test fun loadClampsPositionPastDuration() = runTest {
        insertSongs(1, durationMs = 60_000)
        repo.save(queue(listOf(1), positionMs = 60_000))

        assertEquals(0L, repo.loadRestorable()!!.queue.positionMs)
    }

    @Test fun loadWithNothingSavedIsNull() = runTest {
        assertNull(repo.loadRestorable())
    }

    @Test fun loadIsNullWhenNoSavedSongSurvives() = runTest {
        repo.save(queue(listOf(1, 2)))
        assertNull(repo.loadRestorable())
    }

    @Test fun clearForgetsTheQueue() = runTest {
        insertSongs(1)
        repo.save(queue(listOf(1)))
        repo.clear()
        assertNull(repo.loadRestorable())
    }

    @Test fun savePositionUpdatesLoadedPosition() = runTest {
        insertSongs(1, 2)
        repo.save(queue(listOf(1, 2), currentIndex = 0, positionMs = 1_000))
        repo.savePosition(currentIndex = 1, positionMs = 77_000)

        val loaded = repo.loadRestorable()!!
        assertEquals(1, loaded.queue.currentIndex)
        assertEquals(77_000L, loaded.queue.positionMs)
        assertEquals(listOf(1L, 2L), loaded.queue.items.map { it.songId })
    }

    @Test fun queueOver999SongsLoads() = runTest {
        val ids = (1L..1_200L).toList()
        db.songDao().applySync(ids.map { songEntity(it) }, emptyList())
        repo.save(queue(ids, currentIndex = 1_100))

        val loaded = repo.loadRestorable()!!
        assertEquals(1_200, loaded.songs.size)
        assertEquals(1_100, loaded.queue.currentIndex)
        assertEquals(ids, loaded.songs.map { it.id })
    }
}
