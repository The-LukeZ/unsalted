package com.thelukez.unsalted.data.db

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** One audio file from MediaStore. [id] is the MediaStore `_ID`. Null tag fields mean "unknown". */
@Entity(
    tableName = "songs",
    indices = [
        Index("titleKey"),
        Index("artistKey"),
        Index("albumId"),
        Index("relativePath"),
    ],
)
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val titleKey: String,
    val artist: String?,
    val artistKey: String,
    val album: String?,
    val albumKey: String,
    val albumArtist: String?,
    val albumId: Long,
    val durationMs: Long,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    val genre: String?,
    val relativePath: String,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val generationModified: Long,
)
