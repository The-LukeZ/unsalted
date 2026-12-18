package com.thelukez.unsalted.data.mediastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.data.db.PlaylistEntity
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.testing.FakeMediaRescanner
import com.thelukez.unsalted.testing.FakeMediaStoreSource
import com.thelukez.unsalted.testing.mediaStoreSong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class LibrarySyncerTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: SongDao
    private val source = FakeMediaStoreSource()
    private val rescanner = FakeMediaRescanner()
    private lateinit var stateStore: SyncStateStore

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.songDao()
    }

    @After fun tearDown() = db.close()

    private fun TestScope.syncer(): LibrarySyncer {
        val file = File(tmp.root, "settings.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        stateStore = SyncStateStore(dataStore)
        return LibrarySyncer(
            source, dao, SettingsRepository(dataStore), rescanner, stateStore,
            StandardTestDispatcher(testScheduler),
        )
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
        assertEquals(SyncResult.Success(0, 1, 0, full = false), syncer.syncAll())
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

    @Test fun renamedSongsRescannedInOneCall() = runTest {
        val syncer = syncer()
        source.songs = (1L..3L).map { mediaStoreSong(it, displayName = "old$it.mp3") }
        syncer.syncAll()
        source.songs = (1L..3L).map { mediaStoreSong(it, displayName = "new$it.mp3", generationModified = 2) }
        syncer.syncAll()
        assertEquals(
            listOf(
                listOf(
                    "/storage/emulated/0/Music/new1.mp3",
                    "/storage/emulated/0/Music/new2.mp3",
                    "/storage/emulated/0/Music/new3.mp3",
                ),
            ),
            rescanner.waitedScans,
        )
    }

    @Test fun throwingRescannerDoesNotFailSync() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3"))
        syncer.syncAll()
        rescanner.failure = IOException("scanner died")
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3", generationModified = 2))
        assertEquals(SyncResult.Success(0, 1, 0, full = false), syncer.syncAll())
        assertEquals("new.mp3", dao.getAll().single().displayName)
    }

    @Test fun hangingRescannerDoesNotBlockSync() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3"))
        syncer.syncAll()
        rescanner.scanDone = CompletableDeferred()
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3", generationModified = 2))
        assertEquals(SyncResult.Success(0, 1, 0, full = false), syncer.syncAll())
        assertEquals(1, rescanner.waitedScans.size)
    }

    @Test fun blankPathIsNotRescanned() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3"))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3", dataPath = "  ", generationModified = 2))
        syncer.syncAll()
        assertTrue(rescanner.waitedScans.isEmpty())
    }

    @Test fun filterRejectedRenameIsRemoved() = runTest {
        val file = File(tmp.root, "settings.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val settings = SettingsRepository(dataStore)
        settings.setExcludedFolders(setOf("Skip/"))
        stateStore = SyncStateStore(dataStore)
        val syncer = LibrarySyncer(source, dao, settings, rescanner, stateStore, StandardTestDispatcher(testScheduler))
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3", relativePath = "Music/"), mediaStoreSong(2))
        syncer.syncAll()
        source.songs = listOf(
            mediaStoreSong(1, displayName = "new.mp3", relativePath = "Skip/", generationModified = 2),
            mediaStoreSong(2),
        )
        assertEquals(SyncResult.Success(0, 0, 1, full = false), syncer.syncAll())
        assertEquals(listOf(2L), dao.getAll().map { it.id })
        assertTrue(rescanner.waitedScans.isEmpty())
    }

    @Test fun firstSyncFillsRoomAndAppliesFilter() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2, durationMs = 5_000))
        assertEquals(SyncResult.Success(1, 0, 0, full = true), syncer.syncAll())
        assertEquals(listOf(1L), dao.getAll().map { it.id })
    }

    @Test fun secondSyncRemovesDeletedFiles() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1))
        assertEquals(SyncResult.Success(0, 0, 1, full = false), syncer.syncAll())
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
        assertEquals(SyncResult.Success(0, 0, 0, full = true), syncer().syncAll())
    }

    @Test fun secondSyncIsIncrementalAndWritesNothing() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        val result = syncer.syncAll()
        assertEquals(SyncResult.Success(0, 0, 0, full = false), result)
        assertEquals(1, source.fullQueries)
        assertEquals(1, source.changedQueries)
    }

    @Test fun incrementalPicksUpChangeAndDeletion() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, title = "Renamed", generationModified = 2))
        assertEquals(SyncResult.Success(0, 1, 1, full = false), syncer.syncAll())
        assertEquals(listOf(1L), dao.getAll().map { it.id })
        assertEquals("Renamed", dao.getAll().single().title)
    }

    @Test fun incrementalAddsNewSong() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2, generationModified = 2))
        assertEquals(SyncResult.Success(1, 0, 0, full = false), syncer.syncAll())
        assertEquals(listOf(1L, 2L), dao.getAll().map { it.id }.sorted())
    }

    @Test fun changedRowNowFilteredOutIsDeleted() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, durationMs = 5_000, generationModified = 2), mediaStoreSong(2))
        assertEquals(SyncResult.Success(0, 0, 1, full = false), syncer.syncAll())
        assertEquals(listOf(2L), dao.getAll().map { it.id })
    }

    @Test fun changedRowRejectedAndNotInRoomIsIgnored() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2, durationMs = 5_000, generationModified = 2))
        assertEquals(SyncResult.Success(0, 0, 0, full = false), syncer.syncAll())
    }

    private suspend fun storedGeneration(): Long? = stateStore.read()?.volumes?.get("external_primary")?.generation

    @Test fun emptyIdQueryFailsWithoutChangesOrNewState() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        assertEquals(1L, storedGeneration())
        source.idsOverride = emptySet()
        // Song 2 carries a higher generation, so a wrongly advanced mark would make the retry miss song 1's change.
        source.songs = listOf(mediaStoreSong(1, title = "Renamed", generationModified = 2), mediaStoreSong(2, generationModified = 5))
        assertTrue(syncer.syncAll() is SyncResult.Failed)
        assertEquals(listOf("Song 1"), dao.getAll().map { it.title })
        assertEquals(1L, storedGeneration())

        source.idsOverride = null
        assertEquals(SyncResult.Success(1, 1, 0, full = false), syncer.syncAll())
        assertEquals(listOf("Renamed", "Song 2"), dao.getAll().map { it.title }.sorted())
        assertEquals(5L, storedGeneration())
        assertEquals(1, source.fullQueries)
    }

    @Test fun exceptionKeepsOldGeneration() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, title = "Renamed", generationModified = 2), mediaStoreSong(2, generationModified = 5))
        source.error = SecurityException("revoked")
        assertTrue(syncer.syncAll() is SyncResult.Failed)
        assertEquals(1L, storedGeneration())

        source.error = null
        assertEquals(SyncResult.Success(1, 1, 0, full = false), syncer.syncAll())
        assertEquals(1, source.fullQueries)
    }

    @Test fun fullSyncWithEmptyRowsKeepsRoomAndState() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        source.songs = emptyList()
        assertTrue(syncer.syncAll(full = true) is SyncResult.Failed)
        assertEquals(listOf(1L), dao.getAll().map { it.id })
        assertEquals(1L, storedGeneration())

        source.version = "v2"
        assertTrue(syncer.syncAll() is SyncResult.Failed)
        assertEquals(listOf(1L), dao.getAll().map { it.id })
        assertEquals("v1", stateStore.read()?.volumes?.get("external_primary")?.version)
    }

    @Test fun fullFlagForcesFullSync() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        assertEquals(SyncResult.Success(1, 0, 0, full = true), syncer.syncAll(full = true))
        assertEquals(SyncResult.Success(0, 0, 0, full = true), syncer.syncAll(full = true))
        assertEquals(2, source.fullQueries)
        assertEquals(0, source.changedQueries)
    }

    @Test fun versionChangeForcesFullSync() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1))
        syncer.syncAll()
        source.version = "v2"
        assertEquals(SyncResult.Success(0, 0, 0, full = true), syncer.syncAll())
        assertEquals(2, source.fullQueries)
    }

    @Test fun emptySongsTableForcesAFullSyncDespiteMatchingSyncMarks() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        // A restored backup keeps the DataStore sync marks but not the database.
        dao.deleteByIds(listOf(1L, 2L))
        assertEquals(SyncResult.Success(2, 0, 0, full = true), syncer.syncAll())
        assertEquals(listOf(1L, 2L), dao.getAll().map { it.id })
    }

    @Test fun incrementalRescansOnlyRenamedChangedRows() = runTest {
        val syncer = syncer()
        source.songs = listOf(mediaStoreSong(1, displayName = "old.mp3"), mediaStoreSong(2))
        syncer.syncAll()
        source.songs = listOf(mediaStoreSong(1, displayName = "new.mp3", generationModified = 2), mediaStoreSong(2))
        syncer.syncAll()
        assertEquals(listOf("/storage/emulated/0/Music/new.mp3"), rescanner.paths)
    }

    @Test fun excludeThenIncludeKeepsPlaylistEntries() = runTest {
        val file = File(tmp.root, "settings.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val settings = SettingsRepository(dataStore)
        stateStore = SyncStateStore(dataStore)
        val syncer = LibrarySyncer(source, dao, settings, rescanner, stateStore, StandardTestDispatcher(testScheduler))
        val playlists = db.playlistDao()
        source.songs = listOf(mediaStoreSong(1, relativePath = "A/"), mediaStoreSong(2, relativePath = "B/"))
        syncer.syncAll()
        val playlistId = playlists.insert(PlaylistEntity(name = "P", createdAtMs = 1, updatedAtMs = 1))
        playlists.addSongs(playlistId, listOf(1, 2), nowMs = 2)

        settings.setExcludedFolders(setOf("A/"))
        assertEquals(SyncResult.Success(0, 0, 1, full = true), syncer.syncAll())
        assertEquals(listOf(2L), dao.getAll().map { it.id })
        assertEquals(listOf(2L), playlists.observeSongs(playlistId).first().map { it.id })

        settings.setExcludedFolders(emptySet())
        assertEquals(SyncResult.Success(1, 0, 0, full = true), syncer.syncAll())
        assertEquals(listOf(1L, 2L), playlists.observeSongs(playlistId).first().map { it.id })
    }

    @Test fun playlistEntriesSurviveDeletion() = runTest {
        val syncer = syncer()
        val playlists = db.playlistDao()
        source.songs = listOf(mediaStoreSong(1), mediaStoreSong(2))
        syncer.syncAll()
        val playlistId = playlists.insert(PlaylistEntity(name = "A", createdAtMs = 1, updatedAtMs = 1))
        playlists.addSongs(playlistId, listOf(1, 2), nowMs = 2)

        source.songs = listOf(mediaStoreSong(2))
        assertEquals(SyncResult.Success(0, 0, 1, full = false), syncer.syncAll())
        assertEquals(listOf(2L), playlists.observeSongs(playlistId).first().map { it.id })

        // Song returns with the same id: its entry was kept and shows up in its old slot.
        source.songs = listOf(mediaStoreSong(1, generationModified = 3), mediaStoreSong(2))
        syncer.syncAll()
        assertEquals(listOf(1L, 2L), playlists.observeSongs(playlistId).first().map { it.id })
    }
}
