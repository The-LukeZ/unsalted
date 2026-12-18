package com.thelukez.unsalted.data.artwork

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkVersionsTest {
    @Test fun coverEditBumpsTheEditedSongsAndTheirAlbums() {
        val versions = ArtworkVersions()

        versions.coversEdited(songIds = listOf(1L, 2L), albumIds = listOf(10L))

        assertEquals(1, versions.songVersion(1))
        assertEquals(1, versions.songVersion(2))
        assertEquals(0, versions.songVersion(3))
        assertEquals(1, versions.albumVersion(10))
        assertEquals(0, versions.albumVersion(20))
        assertEquals(1, versions.versions.value.song(1))
        assertEquals(1, versions.versions.value.album(10))
    }

    @Test fun eachEditBumpsAgain() {
        val versions = ArtworkVersions()

        versions.coversEdited(listOf(1L), listOf(10L))
        versions.coversEdited(listOf(1L), listOf(10L))

        assertEquals(2, versions.songVersion(1))
        assertEquals(2, versions.albumVersion(10))
    }
}
