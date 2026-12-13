package com.thelukez.lzmusic.data.artwork

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * How often each album's cover was edited in this process. The version goes into the Coil model and cache key
 * ([AlbumArt]) and the player's artwork URI, so caches keyed by album ID alone do not keep showing the old
 * cover, and images already on screen load again. In memory only: after a restart every cache starts empty.
 */
@Singleton
class ArtworkVersions @Inject constructor() {
    private val _versions = MutableStateFlow<Map<Long, Int>>(emptyMap())

    /** Album ID to version; albums never edited are absent (version 0). */
    val versions: StateFlow<Map<Long, Int>> = _versions.asStateFlow()

    fun bump(albumId: Long) {
        _versions.update { it + (albumId to (it[albumId] ?: 0) + 1) }
    }

    fun versionOf(albumId: Long): Int = _versions.value[albumId] ?: 0
}
