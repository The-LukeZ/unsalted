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
class SongDaoSearchTest {
    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: SongDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.songDao()
    }

    @After fun tearDown() = db.close()

    private suspend fun titlesFor(word: String) = dao.searchSongs(escapeLike(word)).first().map { it.title }

    @Test fun percentAndUnderscoreMatchLiterally() = runTest {
        dao.applySync(
            listOf(
                songEntity(1, title = "100% pure"), songEntity(2, title = "1000 pure"),
                songEntity(3, title = "a_b"), songEntity(4, title = "axb"),
            ),
            emptyList(),
        )
        assertEquals(listOf("100% pure"), titlesFor("100%"))
        assertEquals(listOf("a_b"), titlesFor("a_b"))
    }

    @Test fun backslashMatchesLiterally() = runTest {
        dao.applySync(listOf(songEntity(1, title = "ac\\dc"), songEntity(2, title = "acdc")), emptyList())
        assertEquals(listOf("ac\\dc"), titlesFor("ac\\dc"))
    }

    @Test fun songMatchesOnArtistOrAlbum() = runTest {
        dao.applySync(
            listOf(
                songEntity(1, title = "Halo", artist = "Beyonce", album = "I Am"),
                songEntity(2, title = "Other", artist = "Someone", album = "Else"),
            ),
            emptyList(),
        )
        assertEquals(listOf("Halo"), titlesFor("beyonce"))
        assertEquals(listOf("Halo"), titlesFor("i am"))
    }

    @Test fun albumMatchesOnSongArtist() = runTest {
        dao.applySync(
            listOf(
                songEntity(1, title = "Beat It", album = "Thriller", albumId = 10, artist = "Michael Jackson"),
                songEntity(2, title = "Other", album = "Elsewhere", albumId = 20, artist = "Someone"),
            ),
            emptyList(),
        )
        val rows = dao.searchAlbums(escapeLike("jackson")).first()
        assertEquals(listOf(10L), rows.map { it.albumId })
        assertEquals("Thriller", rows.single().album)
    }

    @Test fun albumMatchesOnItsOwnName() = runTest {
        dao.applySync(
            listOf(
                songEntity(1, album = "Thriller", albumId = 10, artist = "A"),
                songEntity(2, album = "Elsewhere", albumId = 20, artist = "B"),
            ),
            emptyList(),
        )
        assertEquals(listOf(10L), dao.searchAlbums(escapeLike("thril")).first().map { it.albumId })
    }

    @Test fun artistsMatchOnKey() = runTest {
        dao.applySync(
            listOf(songEntity(1, artist = "Michael Jackson"), songEntity(2, artist = "Someone"), songEntity(3, artist = null)),
            emptyList(),
        )
        assertEquals(listOf("michael jackson"), dao.searchArtists(escapeLike("jack")).first().map { it.artistKey })
    }
}
