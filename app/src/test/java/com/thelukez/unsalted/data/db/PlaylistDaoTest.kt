package com.thelukez.unsalted.data.db

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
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
class PlaylistDaoTest {
    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: PlaylistDao
    private lateinit var songDao: SongDao
    private lateinit var statsDao: PlayStatsDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.playlistDao()
        songDao = db.songDao()
        statsDao = db.playStatsDao()
    }

    @After fun tearDown() = db.close()

    private suspend fun newPlaylist(name: String = "A"): Long =
        dao.insert(PlaylistEntity(name = name, createdAtMs = 1, updatedAtMs = 1))

    private suspend fun insertSongs(vararg ids: Long) =
        songDao.applySync(ids.map { songEntity(it) }, emptyList())

    @Test fun addSkipsDuplicatesAndAppends() = runTest {
        insertSongs(1, 2, 3)
        val id = newPlaylist()
        assertEquals(2, dao.addSongs(id, listOf(1, 2, 2), nowMs = 5))
        assertEquals(1, dao.addSongs(id, listOf(2, 3), nowMs = 6))
        assertEquals(listOf(1L, 2L, 3L), dao.observeSongs(id).first().map { it.id })
    }

    @Test fun addBumpsUpdatedAt() = runTest {
        insertSongs(1)
        val id = newPlaylist()
        dao.addSongs(id, listOf(1), nowMs = 99)
        assertEquals(99L, dao.get(id)!!.updatedAtMs)
    }

    @Test fun deletingPlaylistCascadesEntries() = runTest {
        insertSongs(1, 2)
        val id = newPlaylist()
        dao.addSongs(id, listOf(1, 2), nowMs = 2)
        dao.delete(id)
        assertNull(dao.observeSummary(id).first())
        // Re-creating a playlist with the same id must not resurrect any entries.
        dao.insert(PlaylistEntity(id = id, name = "B", createdAtMs = 3, updatedAtMs = 3))
        assertEquals(emptyList<Long>(), dao.observeSongs(id).first().map { it.id })
    }

    @Test fun hiddenEntryReappearsWhenSongReturns() = runTest {
        insertSongs(1, 2, 3)
        val id = newPlaylist()
        dao.addSongs(id, listOf(1, 2, 3), nowMs = 2)

        songDao.applySync(emptyList(), listOf(2))
        assertEquals(listOf(1L, 3L), dao.observeSongs(id).first().map { it.id })
        assertEquals(2, dao.observeSummary(id).first()!!.songCount)

        songDao.applySync(listOf(songEntity(2)), emptyList())
        assertEquals(listOf(1L, 2L, 3L), dao.observeSongs(id).first().map { it.id })
        assertEquals(3, dao.observeSummary(id).first()!!.songCount)
    }

    @Test fun reorderKeepsHiddenSlot() = runTest {
        insertSongs(1, 2, 3)
        val id = newPlaylist()
        dao.addSongs(id, listOf(1, 2, 3), nowMs = 2)
        songDao.applySync(emptyList(), listOf(2))

        dao.moveVisible(id, from = 1, to = 0)
        assertEquals(listOf(3L, 1L), dao.observeSongs(id).first().map { it.id })

        songDao.applySync(listOf(songEntity(2)), emptyList())
        assertEquals(listOf(3L, 2L, 1L), dao.observeSongs(id).first().map { it.id })
    }

    @Test fun moveVisibleReordersPlainList() = runTest {
        insertSongs(1, 2, 3, 4)
        val id = newPlaylist()
        dao.addSongs(id, listOf(1, 2, 3, 4), nowMs = 2)
        dao.moveVisible(id, from = 0, to = 2)
        assertEquals(listOf(2L, 3L, 1L, 4L), dao.observeSongs(id).first().map { it.id })
    }

    @Test fun moveVisibleOnLargeListKeepsHiddenSlots() = runTest {
        val all = (1L..3000L).toList()
        insertSongs(*all.toLongArray())
        val id = newPlaylist()
        dao.addSongs(id, all, nowMs = 2)
        val hidden = all.filter { it % 7 == 0L }
        songDao.applySync(emptyList(), hidden)

        val visible = all - hidden.toSet()
        dao.moveVisible(id, from = visible.lastIndex, to = 0)
        val expectedVisible = listOf(visible.last()) + visible.dropLast(1)
        assertEquals(expectedVisible, dao.observeSongs(id).first().map { it.id })

        // Hidden songs come back in their old slots: every 7th place of the full list.
        songDao.applySync(hidden.map { songEntity(it) }, emptyList())
        val queue = expectedVisible.iterator()
        val expectedAll = all.map { if (it % 7 == 0L) it else queue.next() }
        assertEquals(expectedAll, dao.observeSongs(id).first().map { it.id })
    }

    @Test fun removeSongsDeletesOnlyThoseEntries() = runTest {
        insertSongs(*(1L..1200L).toList().toLongArray())
        val id = newPlaylist()
        dao.addSongs(id, (1L..1200L).toList(), nowMs = 2)
        dao.removeSongs(id, (2L..1200L).toList())
        assertEquals(listOf(1L), dao.observeSongs(id).first().map { it.id })
    }

    @Test fun summaryCountsVisibleOnlyAndUsesFirstVisibleCover() = runTest {
        songDao.applySync(
            listOf(songEntity(1, albumId = 10), songEntity(2, albumId = 20), songEntity(3, albumId = 30)),
            emptyList(),
        )
        val id = newPlaylist("Mix")
        val empty = newPlaylist("Empty")
        dao.addSongs(id, listOf(1, 2, 3), nowMs = 2)

        var summary = dao.observeSummary(id).first()!!
        assertEquals(PlaylistSummaryRow(id, "Mix", 1, 3, 10), summary)

        songDao.applySync(emptyList(), listOf(1))
        summary = dao.observeSummary(id).first()!!
        assertEquals(2, summary.songCount)
        assertEquals(20L, summary.coverAlbumId)

        val emptySummary = dao.observeSummary(empty).first()!!
        assertEquals(0, emptySummary.songCount)
        assertNull(emptySummary.coverAlbumId)
        assertEquals(setOf(id, empty), dao.observeSummaries().first().map { it.id }.toSet())
    }

    @Test fun renameAndNames() = runTest {
        val id = newPlaylist("Old")
        dao.rename(id, "New", nowMs = 7)
        assertEquals(listOf(PlaylistNameRow(id, "New")), dao.names())
        assertEquals("New", dao.observeSummary(id).first()!!.name)
        assertEquals(7L, dao.get(id)!!.updatedAtMs)
    }

    @Test fun automaticQueriesOrderAndLimit() = runTest {
        songDao.applySync(
            listOf(
                songEntity(1, dateAddedSec = 100),
                songEntity(2, dateAddedSec = 300),
                songEntity(3, dateAddedSec = 200),
            ),
            emptyList(),
        )
        statsDao.recordPlay(2, nowMs = 10)
        statsDao.recordPlay(2, nowMs = 30)
        statsDao.recordPlay(1, nowMs = 20)

        assertEquals(listOf(2L, 1L), dao.observeMostPlayed(10).first().map { it.id })
        assertEquals(listOf(2L, 1L), dao.observeRecentlyPlayed(10).first().map { it.id })
        assertEquals(listOf(2L), dao.observeMostPlayed(1).first().map { it.id })
        assertEquals(listOf(2L, 3L), dao.observeRecentlyAdded(2).first().map { it.id })
    }

    @Test fun recentlyPlayedNewestFirstAndMostPlayedBreaksTiesByRecency() = runTest {
        insertSongs(1, 2)
        statsDao.recordPlay(1, nowMs = 10)
        statsDao.recordPlay(2, nowMs = 20)
        assertEquals(listOf(2L, 1L), dao.observeRecentlyPlayed(10).first().map { it.id })
        assertEquals(listOf(2L, 1L), dao.observeMostPlayed(10).first().map { it.id })
    }

    @Test fun recordPlayCountsAndStampsLastPlayed() = runTest {
        assertNull(statsDao.get(1))
        statsDao.recordPlay(1, nowMs = 10)
        statsDao.recordPlay(1, nowMs = 25)
        assertEquals(PlayStatsEntity(1, 2, 25), statsDao.get(1))
    }

    @Test fun syncNeverDeletesStats() = runTest {
        insertSongs(1)
        statsDao.recordPlay(1, nowMs = 5)
        songDao.applySync(emptyList(), listOf(1))
        assertEquals(1, statsDao.get(1)!!.playCount)
    }
}
