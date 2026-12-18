package com.thelukez.unsalted.data.tags

import com.thelukez.unsalted.data.db.SongEntity
import com.thelukez.unsalted.data.mediastore.cleanTag
import com.thelukez.unsalted.data.mediastore.cleanTitle
import com.thelukez.unsalted.domain.tags.AudioTags
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.domain.text.normalizeKey
import com.thelukez.unsalted.domain.text.parseTagNumber

/**
 * This row after a successful tag write: the columns of [TagEdit.changedFields] (and their keys) take the
 * written [tags], cleaned the way the library sync cleans MediaStore values, and [displayName] is the file's
 * name afterwards. Every other column stays as MediaStore gave it until the next sync.
 */
fun SongEntity.withEdit(edit: TagEdit, tags: AudioTags, displayName: String): SongEntity {
    var row = copy(displayName = displayName)
    for (field in edit.changedFields) {
        val value = tags.values[field]
        row = when (field) {
            TagField.Title -> cleanTitle(value, displayName).let { row.copy(title = it, titleKey = normalizeKey(it)) }
            TagField.Artist -> value.cleanTag().let { row.copy(artist = it, artistKey = normalizeKey(it ?: "")) }
            TagField.Album -> value.cleanTag().let { row.copy(album = it, albumKey = normalizeKey(it ?: "")) }
            TagField.AlbumArtist -> row.copy(albumArtist = value.cleanTag())
            TagField.Track -> row.copy(trackNumber = parseTagNumber(value))
            TagField.Disc -> row.copy(discNumber = parseTagNumber(value))
            TagField.Year -> row.copy(year = parseTagNumber(value))
            TagField.Genre -> row.copy(genre = value.cleanTag())
        }
    }
    return row
}
