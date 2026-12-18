package com.thelukez.unsalted.domain.tags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldDraftsTest {
    private fun tags(vararg pairs: Pair<TagField, String>) = AudioTags(mapOf(*pairs), null, null)

    @Test fun untouchedMultipleValuesFieldIsKeep() {
        val draft = draftFor(TagField.Album, listOf(tags(TagField.Album to "A"), tags(TagField.Album to "B")))
        assertTrue(draft.multipleValues)
        assertEquals(FieldChange.Keep, draft.toChange())
    }

    @Test fun equalValuesPrefill() {
        val draft = draftFor(TagField.Album, listOf(tags(TagField.Album to "A"), tags(TagField.Album to "A")))
        assertFalse(draft.multipleValues)
        assertEquals("A", draft.initial)
        assertEquals("A", draft.text)
        assertFalse(draft.touched)
    }

    @Test fun allAbsentIsEmptyNotMultiple() {
        val draft = draftFor(TagField.Genre, listOf(tags(), tags()))
        assertFalse(draft.multipleValues)
        assertNull(draft.initial)
        assertEquals("", draft.text)
    }

    @Test fun absentAndPresentIsMultiple() {
        val draft = draftFor(TagField.Genre, listOf(tags(), tags(TagField.Genre to "Rock")))
        assertTrue(draft.multipleValues)
        assertEquals("", draft.text)
    }

    @Test fun touchedBlankClears() {
        val draft = draftFor(TagField.Album, listOf(tags(TagField.Album to "A"))).copy(text = "  ", touched = true)
        assertEquals(FieldChange.Clear, draft.toChange())
    }

    @Test fun touchedBlankOnAbsentFieldIsKeep() {
        val draft = draftFor(TagField.Album, listOf(tags())).copy(text = "", touched = true)
        assertEquals(FieldChange.Keep, draft.toChange())
    }

    @Test fun touchedBlankOnMultipleValuesClears() {
        val draft = draftFor(TagField.Album, listOf(tags(TagField.Album to "A"), tags()))
            .copy(touched = true)
        assertEquals(FieldChange.Clear, draft.toChange())
    }

    @Test fun touchedSameValueIsKeep() {
        val draft = draftFor(TagField.Album, listOf(tags(TagField.Album to "A"))).copy(text = " A ", touched = true)
        assertEquals(FieldChange.Keep, draft.toChange())
    }

    @Test fun touchedNewValueSetsTrimmed() {
        val draft = draftFor(TagField.Album, listOf(tags(TagField.Album to "A"))).copy(text = " B ", touched = true)
        assertEquals(FieldChange.Set("B"), draft.toChange())
    }

    @Test fun touchedMultipleValuesWithTextSets() {
        val draft = draftFor(TagField.Album, listOf(tags(TagField.Album to "A"), tags(TagField.Album to "B")))
            .copy(text = "A", touched = true)
        assertEquals(FieldChange.Set("A"), draft.toChange())
    }
}
