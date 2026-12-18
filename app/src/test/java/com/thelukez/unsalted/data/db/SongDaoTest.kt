package com.thelukez.unsalted.data.db

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.testing.songEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SongDaoTest {
    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: SongDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.songDao()
    }

    @After fun tearDown() = db.close()

    @Test fun librarySummaryCountsSongsAndTakesCoverFromFirstTitle() = runTest {
        assertEquals(LibrarySummaryRow(songCount = 0, coverAlbumId = null), dao.observeLibrarySummary().first())
        dao.applySync(
            listOf(
                songEntity(1, title = "Zebra", albumId = 10),
                songEntity(2, title = "apple", albumId = 20),
                songEntity(3, title = "Mango", albumId = 30),
            ),
            emptyList(),
        )
        assertEquals(LibrarySummaryRow(songCount = 3, coverAlbumId = 20), dao.observeLibrarySummary().first())
    }

    @Test fun getByIdAndUpdate() = runTest {
        dao.applySync(listOf(songEntity(1), songEntity(2)), emptyList())
        dao.update(songEntity(1, title = "Edited"))
        assertEquals("Edited", dao.getById(1)?.title)
        assertEquals("Song 2", dao.getById(2)?.title)
        assertEquals(null, dao.getById(3))
    }

    @Test fun displayNamesInListsOnlyThatFolder() = runTest {
        dao.applySync(
            listOf(
                songEntity(1, relativePath = "Music/", displayName = "a.mp3"),
                songEntity(2, relativePath = "Music/", displayName = "b.mp3"),
                songEntity(3, relativePath = "Music/Sub/", displayName = "c.mp3"),
            ),
            emptyList(),
        )
        assertEquals(listOf("a.mp3", "b.mp3"), dao.displayNamesIn("Music/").sorted())
    }

    @Test fun songCountFollowsTheLibrary() = runTest {
        assertEquals(0, dao.observeSongCount().first())
        dao.applySync(listOf(songEntity(1), songEntity(2)), emptyList())
        assertEquals(2, dao.observeSongCount().first())
    }

    @Test fun albumsGroupByAlbumIdNotName() = runTest {
        dao.applySync(listOf(songEntity(1, album = "Greatest Hits", albumId = 10, artist = "A"),
                             songEntity(2, album = "Greatest Hits", albumId = 20, artist = "B")), emptyList())
        assertEquals(2, dao.observeAlbums().first().size)
    }

    @Test fun variousArtistsAlbumReportsArtistCount() = runTest {
        dao.applySync(listOf(songEntity(1, albumId = 10, artist = "A"), songEntity(2, albumId = 10, artist = "B")), emptyList())
        assertEquals(2, dao.observeAlbums().first().single().artistCount)
    }

    @Test fun untaggedTrackDoesNotCountAsSecondArtist() = runTest {
        dao.applySync(listOf(songEntity(1, albumId = 10, artist = "A"), songEntity(2, albumId = 10, artist = null)), emptyList())
        assertEquals(1, dao.observeAlbums().first().single().artistCount)
    }

    @Test fun unknownArtistSortsLast() = runTest {
        dao.applySync(listOf(songEntity(1, artist = null), songEntity(2, artist = "Zed"), songEntity(3, artist = "abba")), emptyList())
        assertEquals(listOf("abba", "zed", ""), dao.observeArtists().first().map { it.artistKey })
    }

    @Test fun albumSongsOrderByDiscThenTrack() = runTest {
        dao.applySync(listOf(songEntity(1, albumId = 1, discNumber = 2, trackNumber = 1),
                             songEntity(2, albumId = 1, discNumber = 1, trackNumber = 2),
                             songEntity(3, albumId = 1, discNumber = 1, trackNumber = 1)), emptyList())
        assertEquals(listOf(3L, 2L, 1L), dao.observeAlbumSongs(1).first().map { it.id })
    }

    @Test fun songsUnderFolderEscapesLikeWildcards() = runTest {
        dao.applySync(listOf(songEntity(1, relativePath = "Music/100%_Hits/"),
                             songEntity(2, relativePath = "Music/100%_Hits/Live/"),
                             songEntity(3, relativePath = "Music/100X Hits/"),
                             songEntity(4, relativePath = "Music/100%_HitsExtra/")), emptyList())
        assertEquals(setOf(1L, 2L), dao.songsUnderFolder(escapeLike("Music/100%_Hits/")).map { it.id }.toSet())
    }

    @Test fun applySyncUpsertsAndDeletesMoreThanOneChunk() = runTest {
        dao.applySync((1L..1200L).map { songEntity(it) }, emptyList())
        dao.applySync(listOf(songEntity(5, title = "Renamed")), (100L..1200L).toList())
        val all = dao.getAll()
        assertEquals(99, all.size)
        assertEquals("Renamed", all.first { it.id == 5L }.title)
    }
}
