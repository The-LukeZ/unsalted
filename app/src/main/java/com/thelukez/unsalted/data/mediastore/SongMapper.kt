package com.thelukez.unsalted.data.mediastore

import com.thelukez.unsalted.data.db.SongEntity
import com.thelukez.unsalted.domain.text.normalizeKey
import com.thelukez.unsalted.domain.text.parseTagNumber

private const val UNKNOWN_TAG = "<unknown>"

/** Null for a blank tag or MediaStore's `<unknown>` placeholder; otherwise the trimmed value. */
internal fun String?.cleanTag(): String? =
    this?.trim()?.takeIf { it.isNotEmpty() && !it.equals(UNKNOWN_TAG, ignoreCase = true) }

/** The trimmed title, or the file name without its extension when the title is blank. */
internal fun cleanTitle(title: String?, displayName: String): String =
    title?.trim()?.takeIf { it.isNotEmpty() } ?: displayName.substringBeforeLast('.')

fun MediaStoreSong.toEntity(): SongEntity {
    val cleanTitle = cleanTitle(title, displayName)
    val cleanArtist = artist.cleanTag()
    val cleanAlbum = album.cleanTag()
    return SongEntity(
        id = id,
        title = cleanTitle,
        titleKey = normalizeKey(cleanTitle),
        artist = cleanArtist,
        artistKey = normalizeKey(cleanArtist ?: ""),
        album = cleanAlbum,
        albumKey = normalizeKey(cleanAlbum ?: ""),
        albumArtist = albumArtist.cleanTag(),
        albumId = albumId,
        durationMs = durationMs,
        trackNumber = parseTagNumber(cdTrackNumber) ?: track?.rem(1000)?.takeIf { it > 0 },
        discNumber = parseTagNumber(discNumber) ?: track?.div(1000)?.takeIf { it > 0 },
        year = year?.takeIf { it > 0 },
        genre = genre.cleanTag(),
        relativePath = relativePath?.takeUnless { it == "/" } ?: "",
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        dateAddedSec = dateAddedSec,
        dateModifiedSec = dateModifiedSec,
        generationModified = generationModified,
    )
}
