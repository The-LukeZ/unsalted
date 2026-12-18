package com.thelukez.unsalted.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SheetProgressTest {
    @Test fun collapsedAtItsOwnAnchorIsClosed() {
        assertEquals(0f, sheetProgress(offset = 1800f, collapsedAnchor = 1800f, expanded = false))
    }

    @Test fun expandedAtTopIsOpen() {
        assertEquals(1f, sheetProgress(offset = 0f, collapsedAnchor = 1800f, expanded = true))
    }

    @Test fun halfwayIsHalfOpen() {
        assertEquals(0.5f, sheetProgress(offset = 900f, collapsedAnchor = 1800f, expanded = false))
    }

    @Test fun offsetBelowTheAnchorStaysClosed() {
        assertEquals(0f, sheetProgress(offset = 2000f, collapsedAnchor = 1800f, expanded = false))
    }

    @Test fun beforeLayoutOnlyTheValueDecides() {
        assertEquals(0f, sheetProgress(offset = Float.NaN, collapsedAnchor = Float.NaN, expanded = false))
        assertEquals(1f, sheetProgress(offset = Float.NaN, collapsedAnchor = Float.NaN, expanded = true))
        assertEquals(0f, sheetProgress(offset = 1500f, collapsedAnchor = Float.NaN, expanded = false))
    }
}
