package com.thelukez.unsalted.data.tags

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.DigestInputStream
import java.security.MessageDigest

/** [MediaFileAccess] over the songs' MediaStore content URIs. */
class ContentResolverMediaFileAccess(private val contentResolver: ContentResolver) : MediaFileAccess {

    override fun copyTo(songId: Long, target: File, unsyncedCopy: File?) = io(songId) {
        val input = contentResolver.openInputStream(uri(songId)) ?: throw IOException("song $songId: cannot open")
        input.use {
            FileOutputStream(target).use { output ->
                val copy = unsyncedCopy?.let(::FileOutputStream)
                copy.use {
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copy?.write(buffer, 0, read)
                    }
                }
                output.flush()
                output.fd.sync()
            }
        }
    }

    override fun writeBack(source: File, songId: Long): String = io(songId) {
        val descriptor = contentResolver.openFileDescriptor(uri(songId), "rwt")
            ?: throw IOException("song $songId: cannot open for writing")
        val digest = MessageDigest.getInstance("SHA-256")
        ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
            // Hashes what it sends, so the check after the write-back needs no second read of the source.
            DigestInputStream(source.inputStream(), digest).use { it.copyTo(output, BUFFER_SIZE) }
            output.flush()
            output.fd.sync()
        }
        digest.hex()
    }

    override fun sha256Of(songId: Long): String = io(songId) {
        val input = contentResolver.openInputStream(uri(songId)) ?: throw IOException("song $songId: cannot open")
        val digest = MessageDigest.getInstance("SHA-256")
        input.use {
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = it.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.hex()
    }

    private fun MessageDigest.hex(): String = digest().joinToString("") { "%02x".format(it) }

    /**
     * Waits for MediaProvider's background work first: closing the descriptor of [writeBack] queues a scan of the
     * file, and a scan that ends after the rename can store the old name and path again. That is the likely cause
     * of an M4A phone bug: the file was renamed on disk, the row still reported the old name, and the song later
     * came back under a new ID. A name other than the requested one is logged with the row's path.
     */
    override fun rename(songId: Long, newDisplayName: String): String = io(songId) {
        waitForMediaProviderIdle()
        val values = ContentValues().apply { put(MediaStore.Audio.Media.DISPLAY_NAME, newDisplayName) }
        if (contentResolver.update(uri(songId), values, null, null) == 0) {
            throw IOException("song $songId: rename updated no row")
        }
        val actual = queryString(songId, MediaStore.Audio.Media.DISPLAY_NAME)
            ?: throw IOException("song $songId: no display name after rename")
        if (actual != newDisplayName) {
            @Suppress("DEPRECATION") // DATA shows where the file is now, for the log.
            val path = queryString(songId, MediaStore.Audio.Media.DATA)
            Log.w(TAG, "Rename of song $songId to \"$newDisplayName\": MediaStore reports \"$actual\" at $path")
        }
        actual
    }

    override fun absolutePath(songId: Long): String? = io(songId) {
        @Suppress("DEPRECATION") // DATA is the only way to get the path the rescan needs.
        queryString(songId, MediaStore.Audio.Media.DATA)
    }

    override fun hasRow(songId: Long): Boolean = io(songId) {
        // A plain query hides trashed and pending rows, and a trashed song can still be restored from its trash.
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        // A null result means MediaProvider is not reachable (for example right after boot), not that the row is gone.
        val cursor = contentResolver.query(uri(songId), arrayOf(MediaStore.MediaColumns._ID), args, null)
            ?: throw IOException("song $songId: MediaStore query returned null")
        cursor.use { it.moveToFirst() }
    }

    /**
     * What the hidden MediaStore.waitForIdle does: MediaProvider returns once its background thread (which runs
     * the scan queued by closing a written file) is idle. Best effort: on failure the rename goes ahead.
     */
    private fun waitForMediaProviderIdle() {
        try {
            contentResolver.call(MediaStore.AUTHORITY, WAIT_FOR_IDLE_CALL, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Waiting for MediaProvider to finish its scans failed", e)
        }
    }

    private fun queryString(songId: Long, column: String): String? =
        contentResolver.query(uri(songId), arrayOf(column), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun uri(songId: Long): Uri =
        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)

    /** Reports every failure as [IOException], including the [SecurityException] of a file the app may not write. */
    private inline fun <T> io(songId: Long, block: () -> T): T =
        try {
            block()
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("song $songId: ${e.message ?: e.javaClass.simpleName}", e)
        }

    private companion object {
        const val TAG = "MediaFileAccess"

        const val BUFFER_SIZE = 64 * 1024

        /** MediaStore.WAIT_FOR_IDLE_CALL, which is hidden from apps. */
        const val WAIT_FOR_IDLE_CALL = "wait_for_idle"
    }
}
