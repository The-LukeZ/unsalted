package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.mediastore.MediaStoreSong
import com.thelukez.unsalted.data.mediastore.MediaStoreSource
import com.thelukez.unsalted.data.mediastore.VolumeState

class FakeMediaStoreSource : MediaStoreSource {
    var songs: List<MediaStoreSong> = emptyList()
    var error: Exception? = null
    var version = "v1"
    var volumeNames = listOf("external_primary")

    /** When set, [queryAllIds] returns this instead of the ids of [songs]. */
    var idsOverride: Set<Long>? = null
    var fullQueries = 0
    var changedQueries = 0

    override suspend fun queryAllSongs(): List<MediaStoreSong> {
        fullQueries++
        error?.let { throw it }
        return songs
    }

    override suspend fun volumes(): List<VolumeState> {
        val generation = songs.maxOfOrNull { it.generationModified } ?: 0L
        return volumeNames.map { VolumeState(it, version, generation) }
    }

    override suspend fun querySongsChangedSince(volume: String, generation: Long): List<MediaStoreSong> {
        changedQueries++
        error?.let { throw it }
        return songs.filter { it.generationModified >= generation }
    }

    override suspend fun queryAllIds(): Set<Long> = idsOverride ?: songs.mapTo(HashSet()) { it.id }
}
