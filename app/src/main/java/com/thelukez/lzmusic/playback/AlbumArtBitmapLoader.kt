package com.thelukez.lzmusic.playback

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/**
 * MediaStore album URIs are not image streams, so the default loader can't read them.
 * Those go through [ContentResolver.loadThumbnail]; everything else goes to [fallback].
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
            fallback.loadBitmap(uri)
        }

    private fun Uri.isAlbumArtUri(): Boolean =
        toString().startsWith(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI.toString())

    private companion object {
        const val THUMBNAIL_SIZE = 1024
    }
}
