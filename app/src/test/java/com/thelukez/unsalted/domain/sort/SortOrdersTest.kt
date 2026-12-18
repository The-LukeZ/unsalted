package com.thelukez.unsalted.domain.sort

import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.testing.album
import com.thelukez.unsalted.testing.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SortOrdersTest {
    private fun playlist(id: Long, name: String, createdAtMs: Long = 0) = PlaylistSummary(
        key = PlaylistKey.User(id), name = name, songCount = 0, coverAlbumId = null, createdAtMs = createdAtMs,
    )

    @Test fun unknownArtistLastBothWays() {
        val songs = listOf(song(1, artist = null), song(2, artist = "B"), song(3, artist = "A"))
        assertEquals(listOf(3L, 2L, 1L), songs.applySort(SortOrder(SongSortField.Artist)).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), songs.applySort(SortOrder(SongSortField.Artist, descending = true)).map { it.id })
    }

    @Test fun blankArtistCountsAsUnknownAndUnknownsKeepTieOrder() {
        val songs = listOf(song(1, title = "b", artist = " "), song(2, title = "a", artist = null), song(3, artist = "Z"))
        assertEquals(listOf(3L, 2L, 1L), songs.applySort(SortOrder(SongSortField.Artist)).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), songs.applySort(SortOrder(SongSortField.Artist, descending = true)).map { it.id })
    }

    @Test fun unknownAlbumLastBothWays() {
        val songs = listOf(song(1, album = null), song(2, album = "B"), song(3, album = "A"))
        assertEquals(listOf(3L, 2L, 1L), songs.applySort(SortOrder(SongSortField.Album)).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), songs.applySort(SortOrder(SongSortField.Album, descending = true)).map { it.id })
    }

    @Test fun songTitleSortIgnoresCaseAndAccents() {
        val songs = listOf(song(1, title = "b"), song(2, title = "Á"), song(3, title = "C"))
        assertEquals(listOf(2L, 1L, 3L), songs.applySort(SortOrder(SongSortField.Title)).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), songs.applySort(SortOrder(SongSortField.Title, descending = true)).map { it.id })
    }

    @Test fun missingYearLastBothWays() {
        val albums = listOf(album(1, year = 1999), album(2, year = null), album(3, year = 2005))
        assertEquals(listOf(1L, 3L, 2L), albums.applySort(SortOrder(AlbumSortField.Year)).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), albums.applySort(SortOrder(AlbumSortField.Year, descending = true)).map { it.id })
    }

    @Test fun unknownAlbumTitleLastBothWays() {
        val albums = listOf(album(1, title = null), album(2, title = "B"), album(3, title = "A"))
        val ascending = albums.applySort(SortOrder(AlbumSortField.Title))
        assertEquals(listOf(3L, 2L, 1L), ascending.map { it.id })
        assertEquals(listOf(2L, 3L, 1L), albums.applySort(SortOrder(AlbumSortField.Title, descending = true)).map { it.id })
        // The unknown album's '#' section comes after the letters, not before them.
        assertEquals(
            listOf('A' to 0, 'B' to 1, '#' to 2),
            alphabetSections(ascending.map { it.sortKey(AlbumSortField.Title) }),
        )
    }

    @Test fun unknownAlbumArtistLastBothWays() {
        val albums = listOf(album(1, artist = null), album(2, artist = "B"), album(3, artist = "A"))
        assertEquals(listOf(3L, 2L, 1L), albums.applySort(SortOrder(AlbumSortField.Artist)).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), albums.applySort(SortOrder(AlbumSortField.Artist, descending = true)).map { it.id })
    }

    @Test fun tiesBreakOnTitleKeyThenId() {
        val songs = listOf(
            song(1, title = "b", durationMs = 100),
            song(2, title = "a", durationMs = 100),
            song(3, title = "a", durationMs = 100),
        )
        val expected = listOf(2L, 3L, 1L)
        assertEquals(expected, songs.applySort(SortOrder(SongSortField.Duration)).map { it.id })
        assertEquals(expected, songs.applySort(SortOrder(SongSortField.Duration, descending = true)).map { it.id })
    }

    @Test fun durationSortsNumerically() {
        val songs = listOf(song(1, durationMs = 90_000), song(2, durationMs = 600_000), song(3, durationMs = 5_000))
        assertEquals(listOf(3L, 1L, 2L), songs.applySort(SortOrder(SongSortField.Duration)).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), songs.applySort(SortOrder(SongSortField.Duration, true)).map { it.id })
    }

    @Test fun songDateAddedSorts() {
        val songs = listOf(song(1, dateAddedSec = 30), song(2, dateAddedSec = 10), song(3, dateAddedSec = 20))
        assertEquals(listOf(1L, 3L, 2L), songs.applySort(SortOrder(SongSortField.DateAdded)).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), songs.applySort(SortOrder(SongSortField.DateAdded, false)).map { it.id })
    }

    @Test fun dateFieldsDefaultToNewestFirstOthersToAscending() {
        assertTrue(SortOrder(SongSortField.DateAdded).descending)
        assertTrue(SortOrder(AlbumSortField.DateAdded).descending)
        assertTrue(SortOrder(PlaylistSortField.DateCreated).descending)
        assertFalse(SortOrder(SongSortField.Title).descending)
        assertFalse(SortOrder(SongSortField.Duration).descending)
        assertFalse(SortOrder(AlbumSortField.Year).descending)
        assertFalse(SortOrder(ArtistSortField.SongCount).descending)
        assertFalse(SortOrder(PlaylistSortField.Name).descending)
    }

    @Test fun switchingToDateFieldLandsOnNewestFirst() {
        assertEquals(SortOrder(SongSortField.DateAdded, true), SortOrder(SongSortField.Title).withField(SongSortField.DateAdded))
        assertEquals(
            SortOrder(SongSortField.DateAdded, true),
            SortOrder(SongSortField.Title, true).withField(SongSortField.DateAdded),
        )
        assertEquals(
            SortOrder(PlaylistSortField.DateCreated, true),
            SortOrder(PlaylistSortField.Name, true).withField(PlaylistSortField.DateCreated),
        )
    }

    @Test fun switchingAwayFromDateFieldResetsToAscending() {
        assertEquals(SortOrder(SongSortField.Title, false), SortOrder(SongSortField.DateAdded).withField(SongSortField.Title))
        assertEquals(
            SortOrder(SongSortField.Duration, false),
            SortOrder(SongSortField.DateAdded, true).withField(SongSortField.Duration),
        )
    }

    @Test fun switchingBetweenNonDateFieldsKeepsDirection() {
        assertEquals(SortOrder(SongSortField.Artist, true), SortOrder(SongSortField.Title, true).withField(SongSortField.Artist))
        assertEquals(SortOrder(SongSortField.Duration, false), SortOrder(SongSortField.Title).withField(SongSortField.Duration))
    }

    @Test fun dateAddedKeepsDirectionWhenFieldRepicked() {
        assertEquals(SortOrder(SongSortField.DateAdded, false), SortOrder(SongSortField.DateAdded, false).withField(SongSortField.DateAdded))
    }

    @Test fun albumDateAddedUsesNewestSong() {
        val albums = listOf(album(1, latestDateAddedSec = 300), album(2, latestDateAddedSec = 100), album(3, latestDateAddedSec = 200))
        assertEquals(listOf(1L, 3L, 2L), albums.applySort(SortOrder(AlbumSortField.DateAdded)).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), albums.applySort(SortOrder(AlbumSortField.DateAdded, false)).map { it.id })
    }

    @Test fun albumTitleTiesBreakOnId() {
        val albums = listOf(album(5, title = "Same"), album(2, title = "same"), album(9, title = "Aardvark"))
        assertEquals(listOf(9L, 2L, 5L), albums.applySort(SortOrder(AlbumSortField.Title)).map { it.id })
        assertEquals(listOf(2L, 5L, 9L), albums.applySort(SortOrder(AlbumSortField.Title, true)).map { it.id })
    }

    @Test fun artistSongCountDescending() {
        val artists = listOf(Artist("a", "A", 1, 3), Artist("b", "B", 1, 10), Artist("c", "C", 1, 1))
        assertEquals(listOf("b", "a", "c"), artists.applySort(SortOrder(ArtistSortField.SongCount, descending = true)).map { it.key })
    }

    @Test fun artistAlbumCountTiesBreakOnKeyBothWays() {
        val artists = listOf(Artist("b", "B", 2, 1), Artist("a", "A", 2, 1), Artist("c", "C", 5, 1))
        assertEquals(listOf("a", "b", "c"), artists.applySort(SortOrder(ArtistSortField.AlbumCount)).map { it.key })
        assertEquals(listOf("c", "a", "b"), artists.applySort(SortOrder(ArtistSortField.AlbumCount, true)).map { it.key })
    }

    @Test fun unknownArtistNameLastBothWays() {
        val artists = listOf(Artist("", null, 1, 1), Artist("b", "B", 1, 1), Artist("a", "A", 1, 1))
        assertEquals(listOf("a", "b", ""), artists.applySort(SortOrder(ArtistSortField.Name)).map { it.key })
        assertEquals(listOf("b", "a", ""), artists.applySort(SortOrder(ArtistSortField.Name, true)).map { it.key })
    }

    @Test fun playlistNameUsesNormalizedKey() {
        val playlists = listOf(playlist(1, "beta"), playlist(2, "  Alpha "), playlist(3, "Çello"))
        assertEquals(listOf(2L, 1L, 3L), playlists.applySort(SortOrder(PlaylistSortField.Name)).ids())
        assertEquals(listOf(3L, 1L, 2L), playlists.applySort(SortOrder(PlaylistSortField.Name, true)).ids())
    }

    @Test fun playlistDateCreatedTiesBreakOnNameThenId() {
        val playlists = listOf(playlist(1, "b", 5), playlist(2, "a", 5), playlist(3, "a", 5), playlist(4, "z", 1))
        assertEquals(listOf(2L, 3L, 1L, 4L), playlists.applySort(SortOrder(PlaylistSortField.DateCreated)).ids())
        assertEquals(listOf(4L, 2L, 3L, 1L), playlists.applySort(SortOrder(PlaylistSortField.DateCreated, false)).ids())
    }

    @Test fun nameSortsAreFlagged() {
        assertTrue(SortOrder(SongSortField.Title).isNameSort())
        assertTrue(SortOrder(SongSortField.Artist).isNameSort())
        assertTrue(SortOrder(SongSortField.Album).isNameSort())
        assertTrue(SortOrder(AlbumSortField.Title).isNameSort())
        assertTrue(SortOrder(AlbumSortField.Artist).isNameSort())
        assertTrue(SortOrder(ArtistSortField.Name).isNameSort())
        assertTrue(SortOrder(PlaylistSortField.Name).isNameSort())
        assertFalse(SortOrder(SongSortField.Duration).isNameSort())
        assertFalse(SortOrder(SongSortField.DateAdded).isNameSort())
        assertFalse(SortOrder(AlbumSortField.Year).isNameSort())
        assertFalse(SortOrder(AlbumSortField.DateAdded).isNameSort())
        assertFalse(SortOrder(ArtistSortField.SongCount).isNameSort())
        assertFalse(SortOrder(ArtistSortField.AlbumCount).isNameSort())
        assertFalse(SortOrder(PlaylistSortField.DateCreated).isNameSort())
    }

    private fun List<PlaylistSummary>.ids() = map { (it.key as PlaylistKey.User).id }
}
