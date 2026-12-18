package com.thelukez.unsalted.data.tags

import com.thelukez.unsalted.domain.tags.AudioTags
import com.thelukez.unsalted.domain.tags.FieldChange
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.testing.songEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongTagColumnsTest {
    private fun tags(vararg values: Pair<TagField, String>) = AudioTags(values.toMap(), trackTotal = null, discTotal = null)

    @Test fun blankTitleUsesFileName() {
        val edit = TagEdit(mapOf(TagField.Title to FieldChange.Clear))

        val row = songEntity(1, title = "Old").withEdit(edit, tags(), "New Name.mp3")

        assertEquals("New Name", row.title)
        assertEquals("new name", row.titleKey)
        assertEquals("New Name.mp3", row.displayName)
    }

    @Test fun keysAreNormalized() {
        val edit = TagEdit(
            mapOf(
                TagField.Title to FieldChange.Set("Été"),
                TagField.Artist to FieldChange.Set("  The Ärtist "),
                TagField.Album to FieldChange.Set("Ålbum"),
            ),
        )
        val tags = tags(TagField.Title to "Été", TagField.Artist to "  The Ärtist ", TagField.Album to "Ålbum")

        val row = songEntity(1).withEdit(edit, tags, "song1.mp3")

        val expected = songEntity(1, title = "Été", artist = "The Ärtist", album = "Ålbum")
        assertEquals(expected.titleKey, row.titleKey)
        assertEquals("The Ärtist", row.artist)
        assertEquals(expected.artistKey, row.artistKey)
        assertEquals(expected.albumKey, row.albumKey)
    }

    @Test fun blankArtistIsUnknown() {
        val edit = TagEdit(mapOf(TagField.Artist to FieldChange.Set("   "), TagField.Album to FieldChange.Clear))

        val row = songEntity(1, artist = "Someone", album = "Something").withEdit(edit, tags(TagField.Artist to "   "), "song1.mp3")

        assertNull(row.artist)
        assertEquals("", row.artistKey)
        assertNull(row.album)
        assertEquals("", row.albumKey)
    }

    @Test fun unchangedColumnsKeepMediaStoreValues() {
        val before = songEntity(1, title = "Old", year = 1999, trackNumber = 4, discNumber = 2, genre = "Rock")
        val edit = TagEdit(mapOf(TagField.Title to FieldChange.Set("New")))
        // The file's tags disagree with MediaStore on every other column; only the edited one may change.
        val tags = tags(TagField.Title to "New", TagField.Year to "2001", TagField.Track to "9", TagField.Genre to "Jazz")

        val row = before.withEdit(edit, tags, before.displayName)

        assertEquals(before.copy(title = "New", titleKey = "new"), row)
    }

    @Test fun numbersGoThroughTagNumberParsing() {
        val edit = TagEdit(
            mapOf(
                TagField.Track to FieldChange.Set("3/12"),
                TagField.Disc to FieldChange.Set("x"),
                TagField.Year to FieldChange.Set("2004"),
            ),
        )
        val tags = tags(TagField.Track to "3/12", TagField.Disc to "x", TagField.Year to "2004")

        val row = songEntity(1, discNumber = 1).withEdit(edit, tags, "song1.mp3")

        assertEquals(3, row.trackNumber)
        assertNull(row.discNumber)
        assertEquals(2004, row.year)
    }
}
