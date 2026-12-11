package com.thelukez.lzmusic.testing

import com.thelukez.lzmusic.data.mediastore.MediaRescanner

class FakeMediaRescanner : MediaRescanner {
    val paths = mutableListOf<String>()

    override fun rescan(absolutePath: String) {
        paths += absolutePath
    }
}
