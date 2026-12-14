package com.thelukez.lzmusic.data.tags

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContentResolverMediaFileAccessTest {
    /**
     * One audio row. Writing a song back leaves a background scan pending in MediaProvider; when it finishes after
     * a rename, it stores the name and path it read before the rename, like the scan race seen on the phone.
     * MediaStore.waitForIdle lets the pending scan finish first.
     */
    class FakeMediaProvider : ContentProvider() {
        var displayName = "sample_m4a.m4a"
        var scanPending = false
        val calls = mutableListOf<String>()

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

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    }

    private lateinit var provider: FakeMediaProvider
    private lateinit var access: ContentResolverMediaFileAccess

    @Before fun setUp() {
        provider = Robolectric.buildContentProvider(FakeMediaProvider::class.java).create(MediaStore.AUTHORITY).get()
        access = ContentResolverMediaFileAccess(ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver)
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
