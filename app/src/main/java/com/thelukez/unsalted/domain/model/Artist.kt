package com.thelukez.unsalted.domain.model

/** [key] is the normalized artist name; an empty key is "Unknown artist". */
data class Artist(
    val key: String,
    val name: String?,
    val albumCount: Int,
    val songCount: Int,
)
