package com.thelukez.lzmusic.di

import com.thelukez.lzmusic.data.mediastore.ContentResolverMediaStoreSource
import com.thelukez.lzmusic.data.mediastore.MediaRescanner
import com.thelukez.lzmusic.data.mediastore.MediaStoreSource
import com.thelukez.lzmusic.data.mediastore.SystemMediaRescanner
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.data.repository.PlayStatsRepository
import com.thelukez.lzmusic.data.repository.PlaybackStateRepository
import com.thelukez.lzmusic.data.repository.PlaylistRepository
import com.thelukez.lzmusic.data.repository.RoomFavoritesRepository
import com.thelukez.lzmusic.data.repository.RoomLibraryRepository
import com.thelukez.lzmusic.data.repository.RoomPlayStatsRepository
import com.thelukez.lzmusic.data.repository.RoomPlaybackStateRepository
import com.thelukez.lzmusic.data.repository.RoomPlaylistRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class LibraryModule {
    @Binds
    abstract fun bindMediaStoreSource(impl: ContentResolverMediaStoreSource): MediaStoreSource

    @Binds
    abstract fun bindMediaRescanner(impl: SystemMediaRescanner): MediaRescanner

    @Binds
    abstract fun bindLibraryRepository(impl: RoomLibraryRepository): LibraryRepository

    @Binds
    abstract fun bindFavoritesRepository(impl: RoomFavoritesRepository): FavoritesRepository

    @Binds
    abstract fun bindPlaylistRepository(impl: RoomPlaylistRepository): PlaylistRepository

    @Binds
    abstract fun bindPlayStatsRepository(impl: RoomPlayStatsRepository): PlayStatsRepository

    @Binds
    abstract fun bindPlaybackStateRepository(impl: RoomPlaybackStateRepository): PlaybackStateRepository
}
