package com.thelukez.lzmusic.di

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.thelukez.lzmusic.data.db.FavoriteDao
import com.thelukez.lzmusic.data.db.LZMusicDatabase
import com.thelukez.lzmusic.data.db.PlayStatsDao
import com.thelukez.lzmusic.data.db.PlaylistDao
import com.thelukez.lzmusic.data.db.SavedQueueDao
import com.thelukez.lzmusic.data.db.SongDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    // No destructive migration fallback: later schema versions ship real migrations.
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LZMusicDatabase =
        Room.databaseBuilder(context, LZMusicDatabase::class.java, "lzmusic.db")
            .setDriver(BundledSQLiteDriver())
            .build()

    @Provides
    fun provideSongDao(db: LZMusicDatabase): SongDao = db.songDao()

    @Provides
    fun provideFavoriteDao(db: LZMusicDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun providePlaylistDao(db: LZMusicDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun providePlayStatsDao(db: LZMusicDatabase): PlayStatsDao = db.playStatsDao()

    @Provides
    fun provideSavedQueueDao(db: LZMusicDatabase): SavedQueueDao = db.savedQueueDao()
}
