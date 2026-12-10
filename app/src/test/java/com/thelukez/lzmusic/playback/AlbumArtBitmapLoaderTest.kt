package com.thelukez.lzmusic.playback

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.test.core.app.ApplicationProvider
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
class AlbumArtBitmapLoaderTest {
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

    private val resolver: ContentResolver = ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver
    private val fallback = RecordingLoader()
    private val loader = AlbumArtBitmapLoader(resolver, fallback, MoreExecutors.newDirectExecutorService())

    private fun assertRefused(uri: String) {
        val future = loader.loadBitmap(Uri.parse(uri))
        val error = runCatching { future.get() }.exceptionOrNull()
        assertTrue("$uri: $error", error is ExecutionException && error.cause is IllegalArgumentException)
        assertTrue("$uri reached the fallback", fallback.loaded.isEmpty())
    }

    @Test fun fileUriIsRefused() = assertRefused("file:///data/data/com.thelukez.lzmusic/databases/library.db")

    @Test fun otherContentProviderIsRefused() = assertRefused("content://com.android.contacts/contacts/1")

    @Test fun otherMediaStoreTableIsRefused() = assertRefused("content://media/external/audio/media/42")

    @Test fun nonNumericAlbumIdIsRefused() = assertRefused("content://media/external/audio/albums/abc")

    @Test fun extraSegmentAfterAlbumIdIsRefused() = assertRefused("content://media/external/audio/albums/5/art")

    @Test fun albumsRootWithoutIdIsRefused() = assertRefused("content://media/external/audio/albums")

    @Test fun albumUriIsLoadedByResolverNotFallback() {
        // Robolectric has no MediaStore provider, so the thumbnail load fails; it must fail in the resolver path.
        val error = runCatching { loader.loadBitmap(albumArtUri(5)).get() }.exceptionOrNull()
        assertTrue(error is ExecutionException && error.cause !is IllegalArgumentException)
        assertTrue(fallback.loaded.isEmpty())
    }

    @Test fun embeddedArtworkBytesGoToFallback() {
        val bytes = byteArrayOf(1, 2, 3)
        loader.decodeBitmap(bytes)
        assertEquals(listOf(bytes), fallback.decoded)
    }
}
