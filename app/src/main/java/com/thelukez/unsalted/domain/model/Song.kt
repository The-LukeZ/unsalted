package com.thelukez.unsalted.domain.model

/** [titleKey], [artistKey] and [albumKey] are normalized for sorting; an empty artist or album key is unknown. */
data class Song(
    val id: Long,
    val title: String,
    val titleKey: String,
    val artist: String?,
    val album: String?,
    val albumKey: String,
    val albumArtist: String?,
    val albumId: Long,
    val artistKey: String,
    val durationMs: Long,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    val genre: String?,
    val relativePath: String,
    val displayName: String,
    /** MediaStore's MIME type, e.g. "audio/mpeg"; null when MediaStore has none. */
    val mimeType: String?,
    val dateAddedSec: Long,
)

/** Position of [song] in this list by id, or -1 when it is not there (any more). */
fun List<Song>.indexOfSong(song: Song): Int = indexOfFirst { it.id == song.id }
