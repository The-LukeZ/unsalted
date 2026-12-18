package com.thelukez.unsalted.domain.tags

enum class TagField { Title, Artist, Album, AlbumArtist, Track, Disc, Year, Genre }

/**
 * The editable tags of one song. An absent key means no value. [trackTotal] and [discTotal] are read-only:
 * they often share a frame with track and disc, so every edit must keep them.
 */
data class AudioTags(
    val values: Map<TagField, String>,
    val trackTotal: String?,
    val discTotal: String?,
)

sealed interface FieldChange {
    data object Keep : FieldChange

    data class Set(val value: String) : FieldChange

    data object Clear : FieldChange
}

sealed interface ArtworkChange {
    data object Keep : ArtworkChange

    /** Replaces the front cover (or adds one) and keeps every other picture. */
    class Replace(val jpeg: ByteArray) : ArtworkChange

    /** Removes every embedded picture. */
    data object Remove : ArtworkChange
}

data class TagEdit(
    val fields: Map<TagField, FieldChange>,
    val artwork: ArtworkChange = ArtworkChange.Keep,
    val fileBaseName: String? = null,
) {
    val changedFields: Set<TagField> =
        fields.filterValues { it != FieldChange.Keep }.keys

    val isEmpty: Boolean
        get() = changedFields.isEmpty() && artwork == ArtworkChange.Keep && fileBaseName == null
}
