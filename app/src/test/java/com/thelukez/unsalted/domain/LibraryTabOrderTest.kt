package com.thelukez.unsalted.domain

import com.thelukez.unsalted.domain.LibraryTab.Albums
import com.thelukez.unsalted.domain.LibraryTab.Artists
import com.thelukez.unsalted.domain.LibraryTab.Folders
import com.thelukez.unsalted.domain.LibraryTab.Playlists
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryTabOrderTest {
    @Test fun defaultOrderIsPlaylistsFirst() {
        assertEquals(listOf(Playlists, Albums, Artists, Folders), LibraryTabOrder.Default)
    }

    @Test fun nothingStoredGivesTheDefault() {
        assertEquals(LibraryTabOrder.Default, LibraryTabOrder.decode(null))
        assertEquals(LibraryTabOrder.Default, LibraryTabOrder.decode(""))
    }

    @Test fun storedOrderRoundTrips() {
        val order = listOf(Folders, Playlists, Artists, Albums)
        assertEquals("Folders,Playlists,Artists,Albums", LibraryTabOrder.encode(order))
        assertEquals(order, LibraryTabOrder.decode(LibraryTabOrder.encode(order)))
    }

    @Test fun unknownNamesAreDropped() {
        assertEquals(
            listOf(Artists, Playlists, Albums, Folders),
            LibraryTabOrder.sanitize(listOf("Artists", "Podcasts", "", "artists", "Playlists")),
        )
    }

    /** The Songs tab became the All songs playlist; orders stored before that keep the other tabs' places. */
    @Test fun storedSongsTabIsDropped() {
        assertEquals(
            listOf(Folders, Playlists, Albums, Artists),
            LibraryTabOrder.decode("Songs,Folders,Playlists,Albums,Artists"),
        )
    }

    @Test fun missingTabsAreAppendedInDefaultOrder() {
        assertEquals(listOf(Artists, Playlists, Albums, Folders), LibraryTabOrder.sanitize(listOf("Artists")))
    }

    @Test fun duplicatesKeepTheFirstPlace() {
        assertEquals(
            listOf(Albums, Folders, Playlists, Artists),
            LibraryTabOrder.sanitize(listOf("Albums", "Folders", "Albums", "Folders")),
        )
    }

    @Test fun corruptValueStillShowsEveryTabOnce() {
        for (bad in listOf(",,,", "Folders,,Folders", " Albums , Folders ", "Playlists;Albums", "Songs", "\u0000")) {
            val order = LibraryTabOrder.decode(bad)
            assertEquals(bad, LibraryTab.entries.toSet(), order.toSet())
            assertEquals(bad, LibraryTab.entries.size, order.size)
        }
    }

    @Test fun moveShiftsTheOthers() {
        val list = listOf(Playlists, Albums, Artists, Folders)
        assertEquals(listOf(Albums, Artists, Playlists, Folders), list.moved(0, 2))
        assertEquals(listOf(Folders, Playlists, Albums, Artists), list.moved(3, 0))
        assertEquals(list, list.moved(3, 3))
    }

    @Test fun moveOutOfRangeChangesNothing() {
        val list = listOf(Playlists, Albums)
        assertEquals(list, list.moved(-1, 0))
        assertEquals(list, list.moved(0, 2))
    }
}
