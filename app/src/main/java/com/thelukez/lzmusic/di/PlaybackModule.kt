package com.thelukez.lzmusic.di

import com.thelukez.lzmusic.playback.MediaControllerPlayerConnection
import com.thelukez.lzmusic.playback.PlayerConnection
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds
    abstract fun bindPlayerConnection(impl: MediaControllerPlayerConnection): PlayerConnection
}
