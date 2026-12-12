package com.thelukez.lzmusic.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.lzmusic.data.db.LZMusicDatabase
import com.thelukez.lzmusic.data.db.SongDao
import com.thelukez.lzmusic.data.mediastore.LibrarySyncer
import com.thelukez.lzmusic.data.mediastore.MediaStoreWatcher
import com.thelukez.lzmusic.data.mediastore.SyncStateStore
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.testing.FakeMediaRescanner
import com.thelukez.lzmusic.testing.FakeMediaStoreSource
import com.thelukez.lzmusic.testing.songEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class RoomLibraryRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: LZMusicDatabase
    private lateinit var dao: SongDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LZMusicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.songDao()
    }

    @After fun tearDown() = db.close()

    private val TestScope.repo: LibraryRepository
        get() {
            val file = File(tmp.root, "settings.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
            val syncer = LibrarySyncer(
                FakeMediaStoreSource(), dao, SettingsRepository(dataStore), FakeMediaRescanner(), SyncStateStore(dataStore),
                StandardTestDispatcher(testScheduler),
            )
            val watcher = MediaStoreWatcher(ApplicationProvider.getApplicationContext(), syncer, backgroundScope)
            return RoomLibraryRepository(dao, syncer, watcher, backgroundScope)
        }

    @Test fun albumWithoutAlbumArtistAndTwoArtistsIsVarious() = runTest {
        dao.applySync(listOf(songEntity(1, albumId = 10, artist = "A"), songEntity(2, albumId = 10, artist = "B")), emptyList())
        assertTrue(repo.albums.first().single().isVariousArtists)
    }

    @Test fun albumArtistWinsOverTrackArtist() = runTest {
        dao.applySync(listOf(songEntity(1, albumId = 10, artist = "A", albumArtist = "Band")), emptyList())
        val a = repo.albums.first().single()
        assertEquals("Band", a.artist)
        assertFalse(a.isVariousArtists)
    }

    @Test fun folderChildrenComeFromSongPaths() = runTest {
        dao.applySync(listOf(songEntity(1, relativePath = "Music/Rock/"), songEntity(2, relativePath = "Music/")), emptyList())
        assertEquals(listOf(Folder("Music/", "Music", 2)), repo.folderChildren("").first())
    }

    @Test fun songsUnderFolderIncludesSubfolders() = runTest {
        dao.applySync(
            listOf(songEntity(1, relativePath = "Music/"), songEntity(2, relativePath = "Music/Rock/"),
                   songEntity(3, relativePath = "Other/")),
            emptyList(),
        )
        assertEquals(setOf(1L, 2L), repo.songsUnderFolder("Music/").map { it.id }.toSet())
    }
}
