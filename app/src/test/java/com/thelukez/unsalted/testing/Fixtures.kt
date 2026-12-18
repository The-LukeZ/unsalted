package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.db.SongEntity
import com.thelukez.unsalted.data.mediastore.MediaStoreSong
import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.text.normalizeKey

fun mediaStoreSong(
    id: Long,
    title: String? = "Song $id",
    artist: String? = "Artist",
    album: String? = "Album",
    albumArtist: String? = null,
    albumId: Long = 1,
    durationMs: Long = 180_000,
    track: Int? = null,
    cdTrackNumber: String? = null,
    discNumber: String? = null,
    year: Int? = null,
    genre: String? = null,
    relativePath: String? = "Music/",
    displayName: String = "song$id.mp3",
    mimeType: String? = "audio/mpeg",
    sizeBytes: Long = 1_000_000,
    dateAddedSec: Long = 1_700_000_000,
    dateModifiedSec: Long = 1_700_000_000,
    generationModified: Long = 1,
    dataPath: String? = "/storage/emulated/0/${relativePath.orEmpty()}$displayName",
) = MediaStoreSong(
    id = id, title = title, artist = artist, album = album, albumArtist = albumArtist,
    albumId = albumId, durationMs = durationMs, track = track, cdTrackNumber = cdTrackNumber,
    discNumber = discNumber, year = year, genre = genre, relativePath = relativePath,
    displayName = displayName, mimeType = mimeType, sizeBytes = sizeBytes,
    dateAddedSec = dateAddedSec, dateModifiedSec = dateModifiedSec,
    generationModified = generationModified, dataPath = dataPath,
)

fun songEntity(
    id: Long,
    title: String = "Song $id",
    artist: String? = "Artist",
    album: String? = "Album",
    albumArtist: String? = null,
    albumId: Long = 1,
    relativePath: String = "Music/",
    durationMs: Long = 180_000,
    trackNumber: Int? = null,
    discNumber: Int? = null,
    year: Int? = null,
    genre: String? = null,
    displayName: String = "song$id.mp3",
    mimeType: String? = "audio/mpeg",
    sizeBytes: Long = 1_000_000,
    dateAddedSec: Long = 1_700_000_000,
    dateModifiedSec: Long = 1_700_000_000,
    generationModified: Long = 1,
) = SongEntity(
    id = id, title = title, titleKey = normalizeKey(title),
    artist = artist, artistKey = normalizeKey(artist ?: ""),
    album = album, albumKey = normalizeKey(album ?: ""),
    albumArtist = albumArtist, albumId = albumId, durationMs = durationMs,
    trackNumber = trackNumber, discNumber = discNumber, year = year, genre = genre,
    relativePath = relativePath, displayName = displayName, mimeType = mimeType,
    sizeBytes = sizeBytes, dateAddedSec = dateAddedSec, dateModifiedSec = dateModifiedSec,
    generationModified = generationModified,
)

fun song(
    id: Long,
    title: String = "Song $id",
    artist: String? = "Artist",
    album: String? = "Album",
    albumArtist: String? = null,
    albumId: Long = 1,
    durationMs: Long = 180_000,
    trackNumber: Int? = null,
    discNumber: Int? = null,
    year: Int? = null,
    genre: String? = null,
    relativePath: String = "Music/",
    displayName: String = "song$id.mp3",
    mimeType: String? = "audio/mpeg",
    dateAddedSec: Long = 1_700_000_000,
) = Song(
    id = id, title = title, titleKey = normalizeKey(title), artist = artist,
    album = album, albumKey = normalizeKey(album ?: ""), albumArtist = albumArtist,
    albumId = albumId, artistKey = normalizeKey(artist ?: ""), durationMs = durationMs,
    trackNumber = trackNumber, discNumber = discNumber, year = year, genre = genre,
    relativePath = relativePath, displayName = displayName, mimeType = mimeType, dateAddedSec = dateAddedSec,
)

fun album(
    id: Long,
    title: String? = "Album $id",
    artist: String? = "Artist",
    isVariousArtists: Boolean = false,
    year: Int? = null,
    songCount: Int = 1,
    latestDateAddedSec: Long = 1_700_000_000,
) = Album(
    id = id, title = title, titleKey = normalizeKey(title ?: ""), artist = artist,
    artistKey = normalizeKey(artist ?: ""), isVariousArtists = isVariousArtists, year = year,
    songCount = songCount, latestDateAddedSec = latestDateAddedSec,
)
