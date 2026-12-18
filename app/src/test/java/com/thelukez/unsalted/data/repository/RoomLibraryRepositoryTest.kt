package com.thelukez.unsalted.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.data.mediastore.LibrarySyncer
import com.thelukez.unsalted.data.mediastore.MediaStoreWatcher
import com.thelukez.unsalted.data.mediastore.SyncStateStore
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.SearchResults
import com.thelukez.unsalted.testing.FakeMediaRescanner
import com.thelukez.unsalted.testing.FakeMediaStoreSource
import com.thelukez.unsalted.testing.songEntity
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

    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: SongDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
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

    @Test fun songsGroupRankedThenTitleOrder() = runTest {
        dao.applySync(
            listOf(songEntity(1, title = "Heartbeat"), songEntity(2, title = "Beat It"), songEntity(3, title = "The Beatles Song")),
            emptyList(),
        )
        assertEquals(listOf("Beat It", "The Beatles Song", "Heartbeat"), repo.search("beat").first().songs.map { it.title })
    }

    @Test fun searchRequiresEveryWordAcrossTitleArtistAndAlbum() = runTest {
        dao.applySync(
            listOf(
                songEntity(1, title = "Bohemian Rhapsody", artist = "Queen", album = "A Night at the Opera", albumId = 10),
                songEntity(2, title = "Bohemian Like You", artist = "Dandy Warhols", album = "Thirteen Tales", albumId = 20),
            ),
            emptyList(),
        )
        val songMatch = repo.search("queen bohemian").first()
        assertEquals(listOf(1L), songMatch.songs.map { it.id })
        assertEquals(emptyList<Long>(), songMatch.albums.map { it.id })
        assertEquals(emptyList<String>(), songMatch.artists.map { it.key })

        val albumMatch = repo.search("queen opera").first()
        assertEquals(listOf(1L), albumMatch.songs.map { it.id })
        assertEquals(listOf(10L), albumMatch.albums.map { it.id })
        assertEquals(emptyList<String>(), albumMatch.artists.map { it.key })
    }

    @Test fun searchOrdersAlbumsAndArtistsByRankThenKey() = runTest {
        dao.applySync(
            listOf(
                songEntity(1, album = "Heartbeat", albumId = 10, artist = "Heartbeat Band"),
                songEntity(2, album = "The Beatles", albumId = 20, artist = "The Beatles"),
                songEntity(3, album = "Beat Street", albumId = 30, artist = "Beat Street"),
            ),
            emptyList(),
        )
        val results = repo.search("beat").first()
        assertEquals(listOf(30L, 20L, 10L), results.albums.map { it.id })
        assertEquals(listOf("beat street", "the beatles", "heartbeat band"), results.artists.map { it.key })
    }

    @Test fun blankSearchIsEmpty() = runTest {
        dao.applySync(listOf(songEntity(1)), emptyList())
        assertEquals(SearchResults.Empty, repo.search("  ").first())
    }

    @Test fun searchMatchesWildcardCharactersLiterally() = runTest {
        dao.applySync(listOf(songEntity(1, title = "100% pure"), songEntity(2, title = "1000 pure")), emptyList())
        assertEquals(listOf(1L), repo.search("100%").first().songs.map { it.id })
    }
}
