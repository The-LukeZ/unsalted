package com.thelukez.unsalted.domain.model

data class QueueItem(
    val songId: Long,
    val title: String,
    val artist: String?,
    val album: String?,
    val albumId: Long,
    val artistKey: String,
    val durationMs: Long,
)
