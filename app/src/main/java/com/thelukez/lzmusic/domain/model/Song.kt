package com.thelukez.lzmusic.domain.model

data class Song(
    val id: Long,
    val title: String,
    val artist: String?,
    val album: String?,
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
    val dateAddedSec: Long,
)
