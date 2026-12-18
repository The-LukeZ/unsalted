package com.thelukez.unsalted.di

import com.thelukez.unsalted.data.artwork.ArtworkColorSource
import com.thelukez.unsalted.data.artwork.CoilPaletteColorSource
import com.thelukez.unsalted.playback.MediaControllerPlayerConnection
import com.thelukez.unsalted.playback.PlayerConnection
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds
    abstract fun bindPlayerConnection(impl: MediaControllerPlayerConnection): PlayerConnection

    @Binds
    abstract fun bindArtworkColorSource(impl: CoilPaletteColorSource): ArtworkColorSource
}
