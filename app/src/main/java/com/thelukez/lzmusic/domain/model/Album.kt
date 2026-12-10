package com.thelukez.lzmusic.domain.model

/**
 * [artist] is the album artist when tagged, else the track artist.
 * [isVariousArtists] is true when there is no album artist and the tracks have more than one artist.
 */
data class Album(
    val id: Long,
    val title: String?,
    val artist: String?,
    val isVariousArtists: Boolean,
    val year: Int?,
    val songCount: Int,
)
