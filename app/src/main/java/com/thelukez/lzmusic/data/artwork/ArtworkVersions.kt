package com.thelukez.lzmusic.data.artwork

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * How often each album's cover was edited in this process. The version goes into the Coil cache key and the
 * player's artwork URI, so caches keyed by album ID alone do not keep showing the old cover. In memory only:
 * after a restart every cache starts empty anyway.
 */
@Singleton
class ArtworkVersions @Inject constructor() {
    private val versions = ConcurrentHashMap<Long, Int>()

    fun bump(albumId: Long) {
        versions.merge(albumId, 1, Int::plus)
    }

    fun versionOf(albumId: Long): Int = versions[albumId] ?: 0
}
