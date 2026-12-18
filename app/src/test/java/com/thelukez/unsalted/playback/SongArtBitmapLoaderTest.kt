package com.thelukez.unsalted.playback

import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.ExecutionException

@RunWith(RobolectricTestRunner::class)
class SongArtBitmapLoaderTest {
    private class RecordingLoader : BitmapLoader {
        val loaded = mutableListOf<Uri>()
        val decoded = mutableListOf<ByteArray>()
        override fun supportsMimeType(mimeType: String) = true
        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
            decoded += data
            return Futures.immediateFailedFuture(UnsupportedOperationException())
        }
        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            loaded += uri
            return Futures.immediateFailedFuture(UnsupportedOperationException())
        }
    }

    private val cover = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private val requested = mutableListOf<Pair<Long, Int>>()
    private val fallback = RecordingLoader()
    private val loader = SongArtBitmapLoader(
        { songId, sizePx -> requested += songId to sizePx; cover },
        fallback,
        MoreExecutors.newDirectExecutorService(),
    )

    private fun assertRefused(uri: String) {
        val future = loader.loadBitmap(Uri.parse(uri))
        val error = runCatching { future.get() }.exceptionOrNull()
        assertTrue("$uri: $error", error is ExecutionException && error.cause is IllegalArgumentException)
        assertTrue("$uri reached the fallback", fallback.loaded.isEmpty())
        assertTrue("$uri reached the cover loader", requested.isEmpty())
    }

    @Test fun fileUriIsRefused() = assertRefused("file:///data/data/com.thelukez.unsalted/databases/library.db")

    @Test fun otherContentProviderIsRefused() = assertRefused("content://com.android.contacts/contacts/1")

    @Test fun otherMediaStoreTableIsRefused() = assertRefused("content://media/external/audio/albums/42")

    @Test fun nonNumericSongIdIsRefused() = assertRefused("content://media/external/audio/media/abc")

    @Test fun extraSegmentAfterSongIdIsRefused() = assertRefused("content://media/external/audio/media/5/albumart")

    @Test fun mediaRootWithoutIdIsRefused() = assertRefused("content://media/external/audio/media")

    /** The bug: the notification and lock screen showed the album's cover, not the edited song's. */
    @Test fun songUriLoadsThatSongsCover() {
        val bitmap = loader.loadBitmap(songArtUri(42, version = 3)).get()

        assertTrue(bitmap === cover)
        assertEquals(listOf(42L to 1024), requested)
        assertTrue(fallback.loaded.isEmpty())
    }

    @Test fun embeddedArtworkBytesGoToFallback() {
        val bytes = byteArrayOf(1, 2, 3)
        loader.decodeBitmap(bytes)
        assertEquals(listOf(bytes), fallback.decoded)
    }
}
