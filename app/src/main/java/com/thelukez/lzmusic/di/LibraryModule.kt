package com.thelukez.lzmusic.di

import com.thelukez.lzmusic.data.mediastore.ContentResolverMediaStoreSource
import com.thelukez.lzmusic.data.mediastore.MediaStoreSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class LibraryModule {
    @Binds
    abstract fun bindMediaStoreSource(impl: ContentResolverMediaStoreSource): MediaStoreSource
}
