package com.thelukez.lzmusic.data.mediastore

import com.thelukez.lzmusic.data.db.SongEntity
import com.thelukez.lzmusic.domain.text.normalizeKey
import com.thelukez.lzmusic.domain.text.parseTagNumber

private const val UNKNOWN_TAG = "<unknown>"

private fun String?.cleanTag(): String? =
    this?.trim()?.takeIf { it.isNotEmpty() && !it.equals(UNKNOWN_TAG, ignoreCase = true) }

fun MediaStoreSong.toEntity(): SongEntity {
    val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: displayName.substringBeforeLast('.')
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
