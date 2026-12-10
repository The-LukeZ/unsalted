package com.thelukez.lzmusic

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.thelukez.lzmusic.data.artwork.AlbumArtFetcher
import com.thelukez.lzmusic.data.artwork.AlbumArtKeyer
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class LZMusicApplication : Application(), SingletonImageLoader.Factory {

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(AlbumArtKeyer())
                add(AlbumArtFetcher.Factory())
            }
            .crossfade(true)
            .build()
}
