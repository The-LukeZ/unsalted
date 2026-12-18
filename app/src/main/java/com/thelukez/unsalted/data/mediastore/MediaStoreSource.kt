package com.thelukez.unsalted.data.mediastore

/** Reads the device's music rows. The only place the app touches MediaStore for the library. */
interface MediaStoreSource {
    suspend fun queryAllSongs(): List<MediaStoreSong>

    /** Every external volume with its MediaStore version and current generation. */
    suspend fun volumes(): List<VolumeState>

    /** Music rows of [volume] whose GENERATION_MODIFIED is at least [generation]. */
    suspend fun querySongsChangedSince(volume: String, generation: Long): List<MediaStoreSong>

    /** The ids of all music rows on all volumes. */
    suspend fun queryAllIds(): Set<Long>
}
