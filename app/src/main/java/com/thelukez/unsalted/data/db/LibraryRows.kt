package com.thelukez.unsalted.data.db

/** One album, grouped by MediaStore album id. Counts cover every song on the album. */
data class AlbumRow(
    val albumId: Long,
    val album: String?,
    val albumKey: String,
    val albumArtist: String?,
    val artist: String?,
    val artistCount: Int,
    val year: Int?,
    val songCount: Int,
    val latestDateAddedSec: Long,
)

/** An [AlbumRow]'s columns plus the normalized keys of its songs' artists, joined with commas. For search only. */
data class AlbumSearchRow(
    val albumId: Long,
    val album: String?,
    val albumKey: String,
    val albumArtist: String?,
    val artist: String?,
    val artistCount: Int,
    val year: Int?,
    val songCount: Int,
    val latestDateAddedSec: Long,
    val songArtistKeys: String,
) {
    fun toAlbumRow() = AlbumRow(
        albumId = albumId, album = album, albumKey = albumKey, albumArtist = albumArtist, artist = artist,
        artistCount = artistCount, year = year, songCount = songCount, latestDateAddedSec = latestDateAddedSec,
    )
}

/** One artist, grouped by normalized artist key. An empty key means "Unknown artist". */
data class ArtistRow(
    val artistKey: String,
    val artist: String?,
    val albumCount: Int,
    val songCount: Int,
)

/**
 * One playlist for the list screen. [songCount] and [coverAlbumId] consider visible entries only
 * (entries whose song is in the library); the cover is the album of the first visible entry.
 */
data class PlaylistSummaryRow(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val songCount: Int,
    val coverAlbumId: Long?,
)

/** Id and name of a playlist, for duplicate-name checks and "add to playlist" pickers. */
data class PlaylistNameRow(
    val id: Long,
    val name: String,
)

/** Number of songs directly inside one folder (exact relative path). */
data class FolderCountRow(
    val relativePath: String,
    val songCount: Int,
)

/** Size of the library and the album of its first song in title order (the All songs cover). */
data class LibrarySummaryRow(
    val songCount: Int,
    val coverAlbumId: Long?,
)
