package com.thelukez.unsalted.data.mediastore

/** Raw values of one `MediaStore.Audio.Media` row, before cleanup. */
data class MediaStoreSong(
    val id: Long,
    val title: String?,
    val artist: String?,
    val album: String?,
    val albumArtist: String?,
    val albumId: Long,
    val durationMs: Long,
    /** MediaStore `TRACK`: disc * 1000 + track. */
    val track: Int?,
    /** MediaStore `CD_TRACK_NUMBER`, e.g. "4/10". */
    val cdTrackNumber: String?,
    /** MediaStore `DISC_NUMBER`, e.g. "2/2". */
    val discNumber: String?,
    val year: Int?,
    val genre: String?,
    val relativePath: String?,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val generationModified: Long,
    /** MediaStore `DATA`: absolute file path, used only to ask the system to rescan the file. */
    val dataPath: String? = null,
)
