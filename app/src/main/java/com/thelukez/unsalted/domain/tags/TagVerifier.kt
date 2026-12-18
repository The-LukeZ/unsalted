package com.thelukez.unsalted.domain.tags

import java.security.MessageDigest

/** ID3/FLAC picture type of the front cover. */
const val PICTURE_TYPE_FRONT_COVER = 3

/** [type] is the ID3/FLAC picture type, 3 = front cover. */
data class Picture(val type: Int, val sha256: String)

/**
 * What a tag container holds, reduced to hashes so two reads of a file can be compared.
 * [format] names every tag container and version present (e.g. "id3v2.3+id3v1", "wav:info+id3v2.3").
 * [rawFields] maps a raw field ID to the SHA-256 of each raw content, in order.
 * [audioSha256] hashes the compressed samples; it is empty when not computed.
 */
data class TagSnapshot(
    val format: String,
    val rawFields: Map<String, List<String>>,
    val pictures: List<Picture>,
    val audioSha256: String,
)

sealed interface VerifyProblem {
    data class FormatChanged(val before: String, val after: String) : VerifyProblem

    data class OtherFieldChanged(val rawId: String) : VerifyProblem

    data class EditedFieldWrong(val field: TagField, val expected: String?, val actual: String?) : VerifyProblem

    data object TotalsChanged : VerifyProblem

    data object PicturesChanged : VerifyProblem

    data object AudioChanged : VerifyProblem
}

fun ByteArray.sha256Hex(): String =
    MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

/**
 * Compares a file read before and after a tag write. Raw fields are compared except [editedRawIds];
 * every [TagField] must read back as [edit] says; totals, pictures and audio must match as described
 * on [ArtworkChange]. Returns an empty list when the write did exactly what was asked.
 */
fun verifyEdit(
    before: TagSnapshot,
    after: TagSnapshot,
    beforeTags: AudioTags,
    afterTags: AudioTags,
    edit: TagEdit,
    editedRawIds: Set<String>,
): List<VerifyProblem> {
    val problems = mutableListOf<VerifyProblem>()

    if (before.format != after.format) problems += VerifyProblem.FormatChanged(before.format, after.format)

    for (rawId in (before.rawFields.keys + after.rawFields.keys).sorted()) {
        if (rawId in editedRawIds) continue
        if (before.rawFields[rawId] != after.rawFields[rawId]) problems += VerifyProblem.OtherFieldChanged(rawId)
    }

    for (field in TagField.entries) {
        val actual = afterTags.values[field]
        val expected = when (val change = edit.fields[field] ?: FieldChange.Keep) {
            FieldChange.Keep -> beforeTags.values[field]
            is FieldChange.Set -> change.value
            FieldChange.Clear -> null
        }
        if (!sameValue(field, expected, actual)) problems += VerifyProblem.EditedFieldWrong(field, expected, actual)
    }

    if (beforeTags.trackTotal != afterTags.trackTotal || beforeTags.discTotal != afterTags.discTotal) {
        problems += VerifyProblem.TotalsChanged
    }

    if (!picturesAsExpected(before.pictures, after.pictures, edit.artwork)) problems += VerifyProblem.PicturesChanged

    if (before.audioSha256.isNotEmpty() && after.audioSha256.isNotEmpty() &&
        before.audioSha256 != after.audioSha256
    ) {
        problems += VerifyProblem.AudioChanged
    }

    return problems
}

private val numericFields = setOf(TagField.Track, TagField.Disc, TagField.Year)

private fun sameValue(field: TagField, expected: String?, actual: String?): Boolean {
    if (expected == actual) return true
    if (field !in numericFields || expected == null || actual == null) return false
    val a = expected.trim().toIntOrNull()
    val b = actual.trim().toIntOrNull()
    return a != null && a == b
}

private fun picturesAsExpected(before: List<Picture>, after: List<Picture>, change: ArtworkChange): Boolean =
    when (change) {
        ArtworkChange.Keep -> before == after
        ArtworkChange.Remove -> after.isEmpty()
        is ArtworkChange.Replace -> {
            val fronts = after.filter { it.type == PICTURE_TYPE_FRONT_COVER }
            fronts.size == 1 && fronts[0].sha256 == change.jpeg.sha256Hex() &&
                after.filter { it.type != PICTURE_TYPE_FRONT_COVER } ==
                before.filter { it.type != PICTURE_TYPE_FRONT_COVER }
        }
    }
