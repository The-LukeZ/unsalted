package com.thelukez.lzmusic.data.mediastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.lzmusic.data.db.LZMusicDatabase
import com.thelukez.lzmusic.data.db.SongDao
import com.thelukez.lzmusic.data.repository.SettingsRepository
import com.thelukez.lzmusic.testing.FakeMediaRescanner
import com.thelukez.lzmusic.testing.FakeMediaStoreSource
import com.thelukez.lzmusic.testing.mediaStoreSong
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LibrarySyncerTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: LZMusicDatabase
    private lateinit var dao: SongDao
    private val source = FakeMediaStoreSource()
    private val rescanner = FakeMediaRescanner()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LZMusicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.songDao()
    }

    @After fun tearDown() = db.close()

    private fun TestScope.syncer(): LibrarySyncer {
        val file = File(tmp.root, "settings.preferences_pb")
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        return LibrarySyncer(source, dao, settings, rescanner, StandardTestDispatcher(testScheduler))
    }

    @Test fun renamedExistingSongIsRescannedOnceWithItsPath() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3"))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3"))
        syncer.syncAll()
        assertEquals(listOf("/storage/emulated/0/Music/new.mp3"), rescanner.paths)
    }

    @Test fun movedExistingSongIsRescanned() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, relativePath = "Music/"))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, relativePath = "Music/Other/"))
        syncer.syncAll()
        assertEquals(listOf("/storage/emulated/0/Music/Other/song1.mp3"), rescanner.paths)
    }

    @Test fun rescanResultDoesNotTriggerAnotherRescan() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3", title = "old"))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3", title = "old"))
        syncer.syncAll()
        // MediaStore recomputed the title after the rescan; watcher-driven sync runs again.
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3", title = "new", generationModified = 2))
        assertEquals(SyncResult.Success(0, 1, 0), syncer.syncAll())
        syncer.syncAll()
        assertEquals(1, rescanner.paths.size)
        assertEquals("new", dao.getAll().single().title)
    }

    @Test fun metadataOnlyChangeDoesNotRescan() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, title = "a"))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, title = "b", generationModified = 2))
        syncer.syncAll()
        assertTrue(rescanner.paths.isEmpty())
    }

    @Test fun newAndDeletedSongsDoNotRescan() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(3))
        syncer.syncAll()
        assertTrue(rescanner.paths.isEmpty())
    }

    @Test fun renamedSongWithoutPathIsNotRescanned() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3"))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3", dataPath = null))
        syncer.syncAll()
        assertTrue(rescanner.paths.isEmpty())
    }

    @Test fun firstSyncFillsRoomAndAppliesFilter() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2, durationMs = 5_000))
        assertEquals(SyncResult.Success(1, 0, 0), syncer.syncAll())
        assertEquals(listOf(1L), dao.getAll().map { it.id })
    }

    @Test fun secondSyncRemovesDeletedFiles() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1))
        assertEquals(SyncResult.Success(0, 0, 1), syncer.syncAll())
    }

    @Test fun sourceFailureKeepsCache() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        source.error = SecurityException("revoked")
        assertTrue(syncer.syncAll() is SyncResult.Failed)
        assertEquals(1, dao.getAll().size)
    }

    @Test fun emptyMediaStoreKeepsExistingCache() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        source.songs = emptyList()
        assertTrue(syncer.syncAll() is SyncResult.Failed)
        assertEquals(1, dao.getAll().size)
    }

    @Test fun emptyMediaStoreOnEmptyCacheSucceeds() = runTest {
        assertEquals(SyncResult.Success(0, 0, 0), syncer().syncAll())
    }
}
