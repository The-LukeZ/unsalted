package com.thelukez.unsalted.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.thelukez.unsalted.domain.model.PlaylistKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackStackTest {
    private fun stack(vararg keys: NavKey): MutableList<NavKey> = mutableListOf(*keys)

    @Test fun tagEditorOpensOnTopOfTheCurrentScreen() {
        val s = stack(LibraryRoute, AlbumRoute(1))
        assertTrue(s.openTagEditorIfNotOpen(5))
        assertEquals(listOf(LibraryRoute, AlbumRoute(1), TagEditorRoute(5)), s)
    }

    /** A second tap, or Edit tags from the Now Playing sheet over an open editor, adds nothing. */
    @Test fun secondTagEditorIsNotStackedOnTheFirst() {
        val s = stack(LibraryRoute, AlbumRoute(1))
        s.openTagEditorIfNotOpen(5)
        assertFalse(s.openTagEditorIfNotOpen(6))
        assertEquals(listOf(LibraryRoute, AlbumRoute(1), TagEditorRoute(5)), s)
    }

    @Test fun popAboveRootRemovesTheTopEntry() {
        val s = stack(LibraryRoute, AlbumRoute(1), ArtistRoute("a"))
        assertTrue(s.popAboveRoot())
        assertEquals(listOf(LibraryRoute, AlbumRoute(1)), s)
    }

    @Test fun popAboveRootNeverRemovesTheRoot() {
        val s = stack(LibraryRoute)
        assertFalse(s.popAboveRoot())
        assertEquals(listOf<NavKey>(LibraryRoute), s)
    }

    @Test fun doubleBackLeavesTheRoot() {
        val s = stack(LibraryRoute, AlbumRoute(1))
        s.popAboveRoot()
        s.popAboveRoot()
        assertEquals(listOf<NavKey>(LibraryRoute), s)
    }

    @Test fun popIfTopRemovesOnlyItsOwnEntry() {
        val s = stack(LibraryRoute, PlaylistRoute(PlaylistKey.AllSongs))
        assertTrue(s.popIfTop(PlaylistRoute(PlaylistKey.AllSongs)))
        assertEquals(listOf<NavKey>(LibraryRoute), s)
    }

    /** The exiting screen's back arrow tapped a second time while it slides out. */
    @Test fun repeatedCloseOfALeftScreenDoesNothing() {
        val s = stack(LibraryRoute, PlaylistRoute(PlaylistKey.AllSongs))
        s.popIfTop(PlaylistRoute(PlaylistKey.AllSongs))
        assertFalse(s.popIfTop(PlaylistRoute(PlaylistKey.AllSongs)))
        assertEquals(listOf<NavKey>(LibraryRoute), s)
    }

    /** A close from a screen that is no longer on top (e.g. a late "playlist deleted" event) leaves the top alone. */
    @Test fun closeFromAScreenBelowTheTopDoesNothing() {
        val s = stack(LibraryRoute, PlaylistRoute(PlaylistKey.User(3)), AlbumRoute(1))
        assertFalse(s.popIfTop(PlaylistRoute(PlaylistKey.User(3))))
        assertEquals(listOf(LibraryRoute, PlaylistRoute(PlaylistKey.User(3)), AlbumRoute(1)), s)
    }

    @Test fun popIfTopNeverRemovesTheRoot() {
        val s = stack(LibraryRoute)
        assertFalse(s.popIfTop(LibraryRoute))
        assertEquals(listOf<NavKey>(LibraryRoute), s)
    }
}
