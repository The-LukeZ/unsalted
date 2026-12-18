package com.thelukez.unsalted.data.mediastore

import com.thelukez.unsalted.testing.songEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFilterTest {
    @Test fun keepsExactlyMinimumLength() = assertTrue(LibraryFilter().accepts(songEntity(1, durationMs = 30_000)))

    @Test fun dropsShorterTracks() = assertFalse(LibraryFilter().accepts(songEntity(1, durationMs = 29_999)))

    @Test fun keepsUnknownDuration() = assertTrue(LibraryFilter().accepts(songEntity(1, durationMs = 0)))

    @Test fun pickedFolderExcludesItsSubfolders() {
        val f = LibraryFilter(excludedFolders = setOf("Music/WhatsApp/"))
        assertFalse(f.accepts(songEntity(1, relativePath = "Music/WhatsApp/")))
        assertFalse(f.accepts(songEntity(2, relativePath = "music/whatsapp/Audio/")))
        assertTrue(f.accepts(songEntity(3, relativePath = "Music/WhatsApp Backup/")))
    }

    @Test fun rejectionReasonNamesTheRuleThatRejected() {
        val f = LibraryFilter(excludedFolders = setOf("Music/Voice/"))
        assertNull(f.rejectionReason(songEntity(1)))
        assertEquals("duration 29999 ms < 30000 ms", f.rejectionReason(songEntity(2, durationMs = 29_999)))
        assertEquals("folder Music/Voice/", f.rejectionReason(songEntity(3, relativePath = "Music/Voice/2024/")))
    }

    @Test fun excludedFolderMatchesWholeSegmentsOnly() {
        val f = LibraryFilter(excludedFolders = setOf("Music/Voice"))
        assertFalse(f.accepts(songEntity(1, relativePath = "Music/Voice/")))
        assertFalse(f.accepts(songEntity(2, relativePath = "music/voice/2024/")))
        assertTrue(f.accepts(songEntity(3, relativePath = "Music/Voice Notes/")))
    }
}
