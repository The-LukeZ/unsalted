package com.thelukez.lzmusic.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * `room3-testing`'s MigrationTestHelper reads the exported schemas from the merged assets, which
 * Robolectric unit tests do not receive, so this builds the v1 file straight from `schemas/.../1.json`
 * and lets the real v2 database class migrate and validate it.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbFile = context.getDatabasePath("migration-test.db")

    @Test fun migrate1To2KeepsSongsAndAddsFavorites() = runTest {
        dbFile.parentFile?.mkdirs()
        createV1Database(dbFile)

        val db = Room.databaseBuilder(context, LZMusicDatabase::class.java, dbFile.absolutePath)
            .setDriver(AndroidSQLiteDriver())
            .build()
        try {
            assertEquals(listOf(7L), db.songDao().observeSongs().first().map { it.id })
            assertEquals(emptyList<Long>(), db.favoriteDao().observeIds().first())
            assertEquals(true, db.favoriteDao().toggle(7, nowMs = 1))
        } finally {
            db.close()
        }
    }

    private fun createV1Database(file: File) {
        val schema = JSONObject(File("schemas/${LZMusicDatabase::class.java.name}/1.json").readText())
            .getJSONObject("database")
        val connection: SQLiteConnection = AndroidSQLiteDriver().open(file.absolutePath)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                connection.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                for (j in 0 until (indices?.length() ?: 0)) {
                    connection.execSQL(indices!!.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) connection.execSQL(setup.getString(i))
            connection.execSQL(
                "INSERT INTO songs (id, title, titleKey, artistKey, albumKey, albumId, durationMs, relativePath, " +
                    "displayName, sizeBytes, dateAddedSec, dateModifiedSec, generationModified) " +
                    "VALUES (7, 'Song', 'song', '', '', 0, 1000, 'Music/', 'song.mp3', 10, 1, 1, 1)"
            )
            connection.execSQL("PRAGMA user_version = 1")
        } finally {
            connection.close()
        }
    }
}
