package com.thelukez.lzmusic.data.db

import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(entities = [SongEntity::class], version = 1, exportSchema = true)
abstract class LZMusicDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
}
