package com.thelukez.lzmusic.data.mediastore

/** Reads the device's music rows. The only place the app touches MediaStore for the library. */
interface MediaStoreSource {
    suspend fun queryAllSongs(): List<MediaStoreSong>
}
