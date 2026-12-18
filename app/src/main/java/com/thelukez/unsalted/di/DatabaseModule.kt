package com.thelukez.unsalted.di

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.thelukez.unsalted.data.db.FavoriteDao
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.data.db.PlayStatsDao
import com.thelukez.unsalted.data.db.PlaylistDao
import com.thelukez.unsalted.data.db.SavedQueueDao
import com.thelukez.unsalted.data.db.SongDao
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
    fun provideDatabase(@ApplicationContext context: Context): UnsaltedDatabase =
        Room.databaseBuilder(context, UnsaltedDatabase::class.java, "unsalted.db")
            .setDriver(BundledSQLiteDriver())
            .build()

    @Provides
    fun provideSongDao(db: UnsaltedDatabase): SongDao = db.songDao()

    @Provides
    fun provideFavoriteDao(db: UnsaltedDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun providePlaylistDao(db: UnsaltedDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun providePlayStatsDao(db: UnsaltedDatabase): PlayStatsDao = db.playStatsDao()

    @Provides
    fun provideSavedQueueDao(db: UnsaltedDatabase): SavedQueueDao = db.savedQueueDao()
}
