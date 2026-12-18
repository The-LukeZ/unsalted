package com.thelukez.unsalted.domain.model

/**
 * [artist] is the album artist when tagged, else the track artist.
 * [isVariousArtists] is true when there is no album artist and the tracks have more than one artist.
 * [titleKey] and [artistKey] are normalized for sorting (an empty [artistKey] is unknown);
 * [latestDateAddedSec] is the date of the newest song on the album.
 */
data class Album(
    val id: Long,
    val title: String?,
    val titleKey: String,
    val artist: String?,
    val artistKey: String,
    val isVariousArtists: Boolean,
    val year: Int?,
    val songCount: Int,
    val latestDateAddedSec: Long,
)
