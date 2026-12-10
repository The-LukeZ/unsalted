package com.thelukez.lzmusic.data.db

/** One album, grouped by MediaStore album id. Counts cover every song on the album. */
data class AlbumRow(
    val albumId: Long,
    val album: String?,
    val albumArtist: String?,
    val artist: String?,
    val artistCount: Int,
    val year: Int?,
    val songCount: Int,
)

/** One artist, grouped by normalized artist key. An empty key means "Unknown artist". */
data class ArtistRow(
    val artistKey: String,
    val artist: String?,
    val albumCount: Int,
    val songCount: Int,
)

/** Number of songs directly inside one folder (exact relative path). */
data class FolderCountRow(
    val relativePath: String,
    val songCount: Int,
)
