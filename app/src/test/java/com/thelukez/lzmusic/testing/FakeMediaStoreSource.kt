package com.thelukez.lzmusic.testing

import com.thelukez.lzmusic.data.mediastore.MediaStoreSong
import com.thelukez.lzmusic.data.mediastore.MediaStoreSource

class FakeMediaStoreSource : MediaStoreSource {
    var songs: List<MediaStoreSong> = emptyList()
    var error: Exception? = null
    var queries = 0

    override suspend fun queryAllSongs(): List<MediaStoreSong> {
        queries++
        error?.let { throw it }
        return songs
    }
}
