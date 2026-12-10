package com.thelukez.lzmusic.testing

import com.thelukez.lzmusic.data.mediastore.MediaStoreSong
import com.thelukez.lzmusic.data.mediastore.MediaStoreSource

class FakeMediaStoreSource : MediaStoreSource {
    var songs: List<MediaStoreSong> = emptyList()
    var error: Exception? = null

    override suspend fun queryAllSongs(): List<MediaStoreSong> {
        error?.let { throw it }
        return songs
    }
}
