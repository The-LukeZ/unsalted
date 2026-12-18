package com.thelukez.unsalted.di

import com.thelukez.unsalted.data.mediastore.ContentResolverMediaStoreSource
import com.thelukez.unsalted.data.mediastore.MediaRescanner
import com.thelukez.unsalted.data.mediastore.MediaStoreSource
import com.thelukez.unsalted.data.mediastore.SystemMediaRescanner
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.data.repository.PlayStatsRepository
import com.thelukez.unsalted.data.repository.PlaybackStateRepository
import com.thelukez.unsalted.data.repository.PlaylistRepository
import com.thelukez.unsalted.data.repository.RoomFavoritesRepository
import com.thelukez.unsalted.data.repository.RoomLibraryRepository
import com.thelukez.unsalted.data.repository.RoomPlayStatsRepository
import com.thelukez.unsalted.data.repository.RoomPlaybackStateRepository
import com.thelukez.unsalted.data.repository.RoomPlaylistRepository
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
