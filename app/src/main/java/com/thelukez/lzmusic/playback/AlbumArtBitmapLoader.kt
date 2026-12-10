package com.thelukez.lzmusic.playback

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/**
 * Loads artwork for MediaStore album URIs only, with [ContentResolver.loadThumbnail]. The session is
 * exported, so a controller can set any artwork URI; anything else (file://, other providers, malformed
 * album URIs) fails instead of being read with this app's permissions. Embedded artwork bytes
 * ([decodeBitmap]) go to [fallback].
 */
class AlbumArtBitmapLoader(
    private val resolver: ContentResolver,
    private val fallback: BitmapLoader,
    private val executor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor()),
) : BitmapLoader {

    override fun supportsMimeType(mimeType: String): Boolean = fallback.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = fallback.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        if (uri.isAlbumArtUri()) {
            executor.submit<Bitmap> { resolver.loadThumbnail(uri, Size(THUMBNAIL_SIZE, THUMBNAIL_SIZE), null) }
        } else {
            Futures.immediateFailedFuture(IllegalArgumentException("Not a MediaStore album art URI: $uri"))
        }

    /** `content://media/external/audio/albums/<numeric id>` and nothing else. */
    private fun Uri.isAlbumArtUri(): Boolean {
        val segments = pathSegments
        return scheme == ContentResolver.SCHEME_CONTENT &&
            authority == MediaStore.AUTHORITY &&
            segments.size == ALBUMS_SEGMENTS.size + 1 &&
            segments.take(ALBUMS_SEGMENTS.size) == ALBUMS_SEGMENTS &&
            segments.last().let { it.isNotEmpty() && it.all(Char::isDigit) }
    }

    private companion object {
        const val THUMBNAIL_SIZE = 1024
        val ALBUMS_SEGMENTS: List<String> = MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI.pathSegments
    }
}
