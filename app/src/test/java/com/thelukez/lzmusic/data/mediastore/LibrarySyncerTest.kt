package com.thelukez.lzmusic.data.mediastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.lzmusic.data.db.LZMusicDatabase
import com.thelukez.lzmusic.data.db.SongDao
import com.thelukez.lzmusic.data.repository.SettingsRepository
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
        return LibrarySyncer(source, dao, settings, StandardTestDispatcher(testScheduler))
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
