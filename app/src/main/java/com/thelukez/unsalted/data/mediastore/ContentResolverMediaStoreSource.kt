package com.thelukez.unsalted.data.mediastore

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import android.util.Log
import com.thelukez.unsalted.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class ContentResolverMediaStoreSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaStoreSource {

    override suspend fun queryAllSongs(): List<MediaStoreSong> {
        if (BuildConfig.DEBUG) logNonMusicRows()
        return querySongs(Media.getContentUri(MediaStore.VOLUME_EXTERNAL), "${Media.IS_MUSIC} != 0", null)
    }

    /**
     * Debug builds only: audio rows the `IS_MUSIC` query leaves out (ringtones, recordings, audiobooks ...), with the
     * flags that explain it. They never reach the library filter, so they would not show in its own log.
     */
    private fun logNonMusicRows() {
        try {
            val columns = arrayOf(
                Media._ID, Media.RELATIVE_PATH, Media.DISPLAY_NAME,
                Media.IS_RINGTONE, Media.IS_NOTIFICATION, Media.IS_ALARM, Media.IS_PODCAST,
                Media.IS_AUDIOBOOK, Media.IS_RECORDING,
            )
            val cursor = context.contentResolver.query(
                Media.getContentUri(MediaStore.VOLUME_EXTERNAL), columns, "${Media.IS_MUSIC} = 0", null, null,
            ) ?: return
            cursor.use { c ->
                while (c.moveToNext()) {
                    val flags = columns.drop(3).filter { c.getInt(c.getColumnIndexOrThrow(it)) != 0 }
                    Log.d(
                        TAG,
                        "Not music, left out of the library: song ${c.getLong(0)} ${c.getString(1)}${c.getString(2)} $flags",
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not log the rows that are not music", e)
        }
    }

    override suspend fun volumes(): List<VolumeState> =
        MediaStore.getExternalVolumeNames(context).map {
            VolumeState(it, MediaStore.getVersion(context, it), MediaStore.getGeneration(context, it))
        }

    override suspend fun querySongsChangedSince(volume: String, generation: Long): List<MediaStoreSong> =
        querySongs(
            Media.getContentUri(volume),
            "${Media.IS_MUSIC} != 0 AND ${Media.GENERATION_MODIFIED} >= ?",
            arrayOf(generation.toString()),
        )

    override suspend fun queryAllIds(): Set<Long> {
        val uri = Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val cursor = context.contentResolver.query(uri, arrayOf(Media._ID), "${Media.IS_MUSIC} != 0", null, null)
            ?: error("MediaStore query returned no cursor")
        return cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(Media._ID)
            buildSet(c.count) { while (c.moveToNext()) add(c.getLong(idCol)) }
        }
    }

    @Suppress("DEPRECATION") // DATA is the only way to get the path the rescan of a renamed file needs.
    private fun querySongs(uri: Uri, selection: String, selectionArgs: Array<String>?): List<MediaStoreSong> {
        val cursor = context.contentResolver.query(uri, PROJECTION, selection, selectionArgs, null)
            ?: error("MediaStore query returned no cursor")
        return cursor.use { c ->
            val col = PROJECTION.associateWith { c.getColumnIndexOrThrow(it) }
            buildList(c.count) {
                while (c.moveToNext()) {
                    add(
                        MediaStoreSong(
                            id = c.getLong(col.getValue(Media._ID)),
                            title = c.stringOrNull(col.getValue(Media.TITLE)),
                            artist = c.stringOrNull(col.getValue(Media.ARTIST)),
                            album = c.stringOrNull(col.getValue(Media.ALBUM)),
                            albumArtist = c.stringOrNull(col.getValue(Media.ALBUM_ARTIST)),
                            albumId = c.longOr0(col.getValue(Media.ALBUM_ID)),
                            durationMs = c.longOr0(col.getValue(Media.DURATION)),
                            track = c.intOrNull(col.getValue(Media.TRACK)),
                            cdTrackNumber = c.stringOrNull(col.getValue(Media.CD_TRACK_NUMBER)),
                            discNumber = c.stringOrNull(col.getValue(Media.DISC_NUMBER)),
                            year = c.intOrNull(col.getValue(Media.YEAR)),
                            genre = c.stringOrNull(col.getValue(Media.GENRE)),
                            relativePath = c.stringOrNull(col.getValue(Media.RELATIVE_PATH)),
                            displayName = c.stringOrNull(col.getValue(Media.DISPLAY_NAME)).orEmpty(),
                            mimeType = c.stringOrNull(col.getValue(Media.MIME_TYPE)),
                            sizeBytes = c.longOr0(col.getValue(Media.SIZE)),
                            dateAddedSec = c.longOr0(col.getValue(Media.DATE_ADDED)),
                            dateModifiedSec = c.longOr0(col.getValue(Media.DATE_MODIFIED)),
                            generationModified = c.longOr0(col.getValue(Media.GENERATION_MODIFIED)),
                            dataPath = c.stringOrNull(col.getValue(Media.DATA)),
                        ),
                    )
                }
            }
        }
    }

    private fun Cursor.stringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)
    private fun Cursor.intOrNull(i: Int): Int? = if (isNull(i)) null else getInt(i)
    private fun Cursor.longOr0(i: Int): Long = if (isNull(i)) 0L else getLong(i)

    private companion object {
        const val TAG = "MediaStoreSource"

        @Suppress("DEPRECATION") // See querySongs.
        val PROJECTION = arrayOf(
            Media._ID, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ARTIST, Media.ALBUM_ID,
            Media.DURATION, Media.TRACK, Media.CD_TRACK_NUMBER, Media.DISC_NUMBER, Media.YEAR,
            Media.GENRE, Media.RELATIVE_PATH, Media.DISPLAY_NAME, Media.MIME_TYPE, Media.SIZE,
            Media.DATE_ADDED, Media.DATE_MODIFIED, Media.GENERATION_MODIFIED,
            Media.DATA,
        )
    }
}
