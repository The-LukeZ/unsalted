package com.thelukez.unsalted.data.tags

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.domain.tags.sha256Hex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ContentResolverMediaFileAccessTest {
    @get:Rule val temp = TemporaryFolder()

    /**
     * One audio row. Writing a song back leaves a background scan pending in MediaProvider; when it finishes after
     * a rename, it stores the name and path it read before the rename, like the scan race seen on the phone.
     * MediaStore.waitForIdle lets the pending scan finish first.
     */
    class FakeMediaProvider : ContentProvider() {
        var displayName = "sample_m4a.m4a"
        var scanPending = false
        val calls = mutableListOf<String>()

        /** The query arguments of every [query] call that had any. */
        val queryArgs = mutableListOf<Bundle>()

        /** Rows that only a query including trashed and pending items finds. */
        var hidden = false

        /** When true, no query finds a row. */
        var noRow = false

        /** When true, a query returns null, like a MediaProvider that is not reachable yet. */
        var nullCursor = false

        /** The song's bytes on disk; set by the test before any open. */
        lateinit var file: File

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if ("t" in mode) file.writeBytes(ByteArray(0))
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }

        override fun onCreate() = true

        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            calls += method
            if (method == "wait_for_idle") scanPending = false
            return null
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            calls += "update"
            val before = displayName
            displayName = values!!.getAsString(MediaStore.MediaColumns.DISPLAY_NAME)
            if (scanPending) {
                scanPending = false
                displayName = before
            }
            return 1
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = MatrixCursor(projection!!).apply {
            addRow(projection.map { if (it == MediaStore.MediaColumns.DISPLAY_NAME) displayName else "/storage/emulated/0/Music/$displayName" })
        }

        override fun query(uri: Uri, projection: Array<out String>?, queryArgs: Bundle?, cancellationSignal: CancellationSignal?): Cursor? {
            if (nullCursor) return null
            if (queryArgs != null) this.queryArgs += queryArgs
            val visible = !noRow && (!hidden || (
                queryArgs?.getInt(MediaStore.QUERY_ARG_MATCH_TRASHED) == MediaStore.MATCH_INCLUDE &&
                    queryArgs.getInt(MediaStore.QUERY_ARG_MATCH_PENDING) == MediaStore.MATCH_INCLUDE
                ))
            return MatrixCursor(projection!!).apply { if (visible) addRow(projection.map { 1L }) }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    }

    private lateinit var provider: FakeMediaProvider
    private lateinit var access: ContentResolverMediaFileAccess

    @Before fun setUp() {
        provider = Robolectric.buildContentProvider(FakeMediaProvider::class.java).create(MediaStore.AUTHORITY).get()
        access = ContentResolverMediaFileAccess(ApplicationProvider.getApplicationContext<Application>().contentResolver)
    }

    /** Trashed and pending rows are hidden from a plain query; recovery must still see them as existing. */
    @Test fun hasRowIncludesTrashedAndPendingRows() {
        provider.hidden = true

        assertTrue(access.hasRow(ID))
        assertEquals(MediaStore.MATCH_INCLUDE, provider.queryArgs.single().getInt(MediaStore.QUERY_ARG_MATCH_TRASHED))
        assertEquals(MediaStore.MATCH_INCLUDE, provider.queryArgs.single().getInt(MediaStore.QUERY_ARG_MATCH_PENDING))
    }

    @Test fun hasRowIsFalseWhenThereIsNoRow() {
        provider.noRow = true

        assertFalse(access.hasRow(ID))
    }

    /** A null result means MediaStore is not reachable, not that the song is gone: recovery must keep its backup. */
    @Test fun hasRowThrowsWhenTheQueryReturnsNull() {
        provider.nullCursor = true

        assertThrows(IOException::class.java) { access.hasRow(ID) }
    }

    @Test fun copyWritesTheTargetAndTheUnsyncedCopy() {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        provider.file = temp.newFile("song.m4a").apply { writeBytes(bytes) }
        val backup = File(temp.root, "backup.m4a")
        val edit = File(temp.root, "edit.m4a")

        access.copyTo(ID, backup, edit)

        assertArrayEquals(bytes, backup.readBytes())
        assertArrayEquals(bytes, edit.readBytes())
    }

    /** Save speed: the write-back hashes what it writes, so the edit copy is not read again to check the result. */
    @Test fun writeBackReturnsTheHashOfTheBytesWritten() {
        provider.file = temp.newFile("song.m4a").apply { writeBytes(ByteArray(300_000) { 7 }) }
        val bytes = ByteArray(100_000) { (it % 13).toByte() }
        val source = File(temp.root, "edit.m4a").apply { writeBytes(bytes) }

        val written = access.writeBack(source, ID)

        assertEquals(bytes.sha256Hex(), written)
        assertArrayEquals(bytes, provider.file.readBytes())
        assertEquals(written, access.sha256Of(ID))
    }

    /** Phone bug (M4A): the rename right after the write-back raced the write-back's scan and read the old name. */
    @Test fun renameWaitsForPendingScansFirst() {
        provider.scanPending = true

        val actual = access.rename(ID, "sample_m4a_1.m4a")

        assertEquals("sample_m4a_1.m4a", actual)
        assertEquals(listOf("wait_for_idle", "update"), provider.calls)
    }

    private companion object {
        const val ID = 56223L
    }
}
