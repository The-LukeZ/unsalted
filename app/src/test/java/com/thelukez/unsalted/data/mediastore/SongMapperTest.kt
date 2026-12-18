package com.thelukez.unsalted.data.mediastore

import com.thelukez.unsalted.testing.mediaStoreSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongMapperTest {
    @Test fun unknownTagsBecomeNull() {
        val e = mediaStoreSong(1, artist = "<unknown>", album = "<UNKNOWN>", albumArtist = " ", genre = null).toEntity()
        assertNull(e.artist)
        assertNull(e.album)
        assertNull(e.albumArtist)
        assertEquals("", e.artistKey)
    }

    @Test fun blankTitleFallsBackToFileName() =
        assertEquals("01 intro", mediaStoreSong(1, title = "", displayName = "01 intro.mp3").toEntity().title)

    @Test fun trackAndDiscPreferStringColumns() {
        val e = mediaStoreSong(1, cdTrackNumber = "4/10", discNumber = "2/2", track = 1009).toEntity()
        assertEquals(4, e.trackNumber)
        assertEquals(2, e.discNumber)
    }

    @Test fun trackAndDiscFallBackToPackedTrack() {
        val e = mediaStoreSong(1, cdTrackNumber = null, discNumber = null, track = 2005).toEntity()
        assertEquals(5, e.trackNumber)
        assertEquals(2, e.discNumber)
    }

    @Test fun zeroYearIsNull() = assertNull(mediaStoreSong(1, year = 0).toEntity().year)

    @Test fun nullRelativePathIsRoot() =
        assertEquals("", mediaStoreSong(1, relativePath = null).toEntity().relativePath)

    @Test fun storageRootSlashIsRoot() =
        assertEquals("", mediaStoreSong(1, relativePath = "/").toEntity().relativePath)
}
