package com.thelukez.lzmusic.domain

import com.thelukez.lzmusic.domain.LibraryTab.Albums
import com.thelukez.lzmusic.domain.LibraryTab.Artists
import com.thelukez.lzmusic.domain.LibraryTab.Folders
import com.thelukez.lzmusic.domain.LibraryTab.Playlists
import com.thelukez.lzmusic.domain.LibraryTab.Songs
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryTabOrderTest {
    @Test fun defaultOrderIsPlaylistsFirst() {
        assertEquals(listOf(Playlists, Songs, Albums, Artists, Folders), LibraryTabOrder.Default)
    }

    @Test fun nothingStoredGivesTheDefault() {
        assertEquals(LibraryTabOrder.Default, LibraryTabOrder.decode(null))
        assertEquals(LibraryTabOrder.Default, LibraryTabOrder.decode(""))
    }

    @Test fun storedOrderRoundTrips() {
        val order = listOf(Folders, Songs, Playlists, Artists, Albums)
        assertEquals("Folders,Songs,Playlists,Artists,Albums", LibraryTabOrder.encode(order))
        assertEquals(order, LibraryTabOrder.decode(LibraryTabOrder.encode(order)))
    }

    @Test fun unknownNamesAreDropped() {
        assertEquals(
            listOf(Songs, Playlists, Albums, Artists, Folders),
            LibraryTabOrder.sanitize(listOf("Songs", "Podcasts", "", "songs", "Playlists")),
        )
    }

    @Test fun missingTabsAreAppendedInDefaultOrder() {
        assertEquals(listOf(Artists, Playlists, Songs, Albums, Folders), LibraryTabOrder.sanitize(listOf("Artists")))
    }

    @Test fun duplicatesKeepTheFirstPlace() {
        assertEquals(
            listOf(Albums, Songs, Playlists, Artists, Folders),
            LibraryTabOrder.sanitize(listOf("Albums", "Songs", "Albums", "Songs")),
        )
    }

    @Test fun corruptValueStillShowsEveryTabOnce() {
        for (bad in listOf(",,,", "Songs,,Songs", " Albums , Folders ", "Playlists;Songs", "\u0000")) {
            val order = LibraryTabOrder.decode(bad)
            assertEquals(bad, LibraryTab.entries.toSet(), order.toSet())
            assertEquals(bad, LibraryTab.entries.size, order.size)
        }
    }

    @Test fun moveShiftsTheOthers() {
        val list = listOf(Playlists, Songs, Albums, Artists, Folders)
        assertEquals(listOf(Songs, Albums, Playlists, Artists, Folders), list.moved(0, 2))
        assertEquals(listOf(Folders, Playlists, Songs, Albums, Artists), list.moved(4, 0))
        assertEquals(list, list.moved(3, 3))
    }

    @Test fun moveOutOfRangeChangesNothing() {
        val list = listOf(Playlists, Songs)
        assertEquals(list, list.moved(-1, 0))
        assertEquals(list, list.moved(0, 2))
    }
}
