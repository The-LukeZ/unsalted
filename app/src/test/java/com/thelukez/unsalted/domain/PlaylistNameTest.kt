package com.thelukez.unsalted.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistNameTest {
    @Test fun trimsAndAccepts() =
        assertEquals(NameCheck.Ok("Road trip"), checkPlaylistName("  Road trip ", emptyMap()))

    @Test fun blankRejected() =
        assertEquals(NameCheck.Invalid(PlaylistNameError.Blank), checkPlaylistName("   ", emptyMap()))

    @Test fun hundredCharsOkHundredOneTooLong() {
        assertTrue(checkPlaylistName("a".repeat(100), emptyMap()) is NameCheck.Ok)
        assertEquals(NameCheck.Invalid(PlaylistNameError.TooLong), checkPlaylistName("a".repeat(101), emptyMap()))
    }

    @Test fun lengthIsCountedAfterTrimming() {
        assertTrue(checkPlaylistName(" " + "a".repeat(100) + " ", emptyMap()) is NameCheck.Ok)
    }

    @Test fun duplicateIgnoresCaseAndSpaces() =
        assertEquals(NameCheck.Invalid(PlaylistNameError.Duplicate), checkPlaylistName(" rock ", mapOf(1L to "Rock")))

    @Test fun renameToOwnNameIsAllowed() =
        assertEquals(NameCheck.Ok("ROCK"), checkPlaylistName("ROCK", mapOf(1L to "Rock"), exceptId = 1))

    @Test fun renameToAnotherPlaylistsNameIsDuplicate() =
        assertEquals(
            NameCheck.Invalid(PlaylistNameError.Duplicate),
            checkPlaylistName("rock", mapOf(1L to "Pop", 2L to "Rock"), exceptId = 1),
        )
}
