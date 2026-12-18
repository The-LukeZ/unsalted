package com.thelukez.unsalted.domain.tags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagVerifierTest {
    private val front = Picture(type = 3, sha256 = "front-old")
    private val back = Picture(type = 4, sha256 = "back")

    private fun snapshot(
        format: String = "id3v2.3",
        raw: Map<String, List<String>> = mapOf("TIT2" to listOf("h-title"), "TALB" to listOf("h-album")),
        pictures: List<Picture> = emptyList(),
        audio: String = "",
    ) = TagSnapshot(format, raw, pictures, audio)

    private fun tags(
        vararg pairs: Pair<TagField, String>,
        trackTotal: String? = null,
        discTotal: String? = null,
    ) = AudioTags(mapOf(*pairs), trackTotal, discTotal)

    private fun verify(
        before: TagSnapshot,
        after: TagSnapshot,
        beforeTags: AudioTags,
        afterTags: AudioTags,
        edit: TagEdit,
        editedRawIds: Set<String> = emptySet(),
    ) = verifyEdit(before, after, beforeTags, afterTags, edit, editedRawIds)

    private val titleEdit = TagEdit(mapOf(TagField.Title to FieldChange.Set("New")))

    @Test fun identicalExceptEditedFieldPasses() {
        val before = snapshot()
        val after = snapshot(raw = mapOf("TIT2" to listOf("h-new"), "TALB" to listOf("h-album")))
        val problems = verify(
            before, after,
            tags(TagField.Title to "Old", TagField.Album to "A"),
            tags(TagField.Title to "New", TagField.Album to "A"),
            titleEdit,
            editedRawIds = setOf("TIT2"),
        )
        assertEquals(emptyList<VerifyProblem>(), problems)
    }

    @Test fun otherRawFieldChangeIsReported() {
        val before = snapshot()
        val after = snapshot(raw = mapOf("TIT2" to listOf("h-new"), "TALB" to listOf("h-other")))
        val problems = verify(
            before, after,
            tags(TagField.Title to "Old"), tags(TagField.Title to "New"),
            titleEdit, setOf("TIT2"),
        )
        assertEquals(listOf<VerifyProblem>(VerifyProblem.OtherFieldChanged("TALB")), problems)
    }

    @Test fun droppedAndAddedRawFieldsAreReported() {
        val before = snapshot()
        val after = snapshot(raw = mapOf("TIT2" to listOf("h-new"), "TCOM" to listOf("h-x")))
        val problems = verify(
            before, after,
            tags(TagField.Title to "Old"), tags(TagField.Title to "New"),
            titleEdit, setOf("TIT2"),
        )
        assertTrue(VerifyProblem.OtherFieldChanged("TALB") in problems)
        assertTrue(VerifyProblem.OtherFieldChanged("TCOM") in problems)
    }

    @Test fun formatVersionChangeIsReported() {
        val problems = verify(
            snapshot(format = "id3v2.3"), snapshot(format = "id3v2.4"),
            tags(TagField.Title to "Old"), tags(TagField.Title to "New"),
            titleEdit, setOf("TIT2", "TALB"),
        )
        assertEquals(listOf<VerifyProblem>(VerifyProblem.FormatChanged("id3v2.3", "id3v2.4")), problems)
    }

    @Test fun setValueReadBackWrongIsReported() {
        val problems = verify(
            snapshot(), snapshot(),
            tags(TagField.Title to "Old"), tags(TagField.Title to "Nope"),
            titleEdit, setOf("TIT2", "TALB"),
        )
        assertEquals(
            listOf<VerifyProblem>(VerifyProblem.EditedFieldWrong(TagField.Title, "New", "Nope")),
            problems,
        )
    }

    @Test fun trackZeroPaddingCountsAsEqual() {
        val edit = TagEdit(mapOf(TagField.Track to FieldChange.Set("3")))
        val problems = verify(
            snapshot(), snapshot(),
            tags(TagField.Track to "1"), tags(TagField.Track to "03"),
            edit, setOf("TIT2", "TALB"),
        )
        assertEquals(emptyList<VerifyProblem>(), problems)
    }

    @Test fun clearedFieldMustBeAbsent() {
        val edit = TagEdit(mapOf(TagField.Genre to FieldChange.Clear))
        val ok = verify(
            snapshot(), snapshot(),
            tags(TagField.Genre to "Rock"), tags(),
            edit, setOf("TIT2", "TALB"),
        )
        assertEquals(emptyList<VerifyProblem>(), ok)
        val bad = verify(
            snapshot(), snapshot(),
            tags(TagField.Genre to "Rock"), tags(TagField.Genre to "Rock"),
            edit, setOf("TIT2", "TALB"),
        )
        assertEquals(
            listOf<VerifyProblem>(VerifyProblem.EditedFieldWrong(TagField.Genre, null, "Rock")),
            bad,
        )
    }

    @Test fun keptFieldMustStayEqual() {
        val problems = verify(
            snapshot(), snapshot(),
            tags(TagField.Title to "Old", TagField.Album to "A"),
            tags(TagField.Title to "Old", TagField.Album to "B"),
            TagEdit(mapOf(TagField.Title to FieldChange.Keep)),
            setOf("TIT2", "TALB"),
        )
        assertEquals(
            listOf<VerifyProblem>(VerifyProblem.EditedFieldWrong(TagField.Album, "A", "B")),
            problems,
        )
    }

    @Test fun droppedTrackTotalIsReported() {
        val problems = verify(
            snapshot(), snapshot(),
            tags(TagField.Track to "1", trackTotal = "12"),
            tags(TagField.Track to "1", trackTotal = null),
            TagEdit(emptyMap()),
        )
        assertEquals(listOf<VerifyProblem>(VerifyProblem.TotalsChanged), problems)
    }

    @Test fun droppedDiscTotalIsReported() {
        val problems = verify(
            snapshot(), snapshot(),
            tags(discTotal = "2"), tags(discTotal = "3"),
            TagEdit(emptyMap()),
        )
        assertEquals(listOf<VerifyProblem>(VerifyProblem.TotalsChanged), problems)
    }

    @Test fun keptPicturesMustBeIdentical() {
        val before = snapshot(pictures = listOf(front, back))
        val same = verify(before, snapshot(pictures = listOf(front, back)), tags(), tags(), TagEdit(emptyMap()))
        assertEquals(emptyList<VerifyProblem>(), same)
        val changed = verify(
            before, snapshot(pictures = listOf(front.copy(sha256 = "other"), back)),
            tags(), tags(), TagEdit(emptyMap()),
        )
        assertEquals(listOf<VerifyProblem>(VerifyProblem.PicturesChanged), changed)
    }

    @Test fun removeNeedsNoPictures() {
        val edit = TagEdit(emptyMap(), artwork = ArtworkChange.Remove)
        val before = snapshot(pictures = listOf(front, back))
        assertEquals(emptyList<VerifyProblem>(), verify(before, snapshot(), tags(), tags(), edit))
        assertEquals(
            listOf<VerifyProblem>(VerifyProblem.PicturesChanged),
            verify(before, snapshot(pictures = listOf(back)), tags(), tags(), edit),
        )
    }

    @Test fun replaceKeepsBackCover() {
        val jpeg = byteArrayOf(1, 2, 3)
        val newFront = Picture(3, jpeg.sha256Hex())
        val edit = TagEdit(emptyMap(), artwork = ArtworkChange.Replace(jpeg))
        val before = snapshot(pictures = listOf(front, back))
        assertEquals(
            emptyList<VerifyProblem>(),
            verify(before, snapshot(pictures = listOf(newFront, back)), tags(), tags(), edit),
        )
        assertEquals(
            listOf<VerifyProblem>(VerifyProblem.PicturesChanged),
            verify(before, snapshot(pictures = listOf(newFront)), tags(), tags(), edit),
        )
    }

    @Test fun replaceNeedsNewFrontHashAndExactlyOneFront() {
        val jpeg = byteArrayOf(1, 2, 3)
        val newFront = Picture(3, jpeg.sha256Hex())
        val edit = TagEdit(emptyMap(), artwork = ArtworkChange.Replace(jpeg))
        val before = snapshot(pictures = listOf(front))
        assertEquals(
            listOf<VerifyProblem>(VerifyProblem.PicturesChanged),
            verify(before, snapshot(pictures = listOf(front)), tags(), tags(), edit),
        )
        assertEquals(
            listOf<VerifyProblem>(VerifyProblem.PicturesChanged),
            verify(before, snapshot(pictures = listOf(newFront, newFront)), tags(), tags(), edit),
        )
    }

    @Test fun audioHashChangeIsReported() {
        val problems = verify(
            snapshot(audio = "aaa"), snapshot(audio = "bbb"),
            tags(), tags(), TagEdit(emptyMap()),
        )
        assertEquals(listOf<VerifyProblem>(VerifyProblem.AudioChanged), problems)
    }

    @Test fun emptyAudioHashIsNotCompared() {
        val problems = verify(
            snapshot(audio = ""), snapshot(audio = "bbb"),
            tags(), tags(), TagEdit(emptyMap()),
        )
        assertEquals(emptyList<VerifyProblem>(), problems)
    }

    @Test fun tagEditChangedFieldsAndIsEmpty() {
        val edit = TagEdit(mapOf(TagField.Title to FieldChange.Keep, TagField.Album to FieldChange.Clear))
        assertEquals(setOf(TagField.Album), edit.changedFields)
        assertEquals(false, edit.isEmpty)
        assertEquals(true, TagEdit(mapOf(TagField.Title to FieldChange.Keep)).isEmpty)
        assertEquals(false, TagEdit(emptyMap(), artwork = ArtworkChange.Remove).isEmpty)
        assertEquals(false, TagEdit(emptyMap(), fileBaseName = "x").isEmpty)
    }
}
