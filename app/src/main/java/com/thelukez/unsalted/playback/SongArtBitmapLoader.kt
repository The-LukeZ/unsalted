package com.thelukez.unsalted.playback

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.thelukez.unsalted.data.artwork.SongCoverLoader
import java.util.concurrent.Executors

/**
 * Loads a song's own cover for the notification and lock screen, for MediaStore song URIs only
 * ([songArtUri]), with [loadCover] (a song ID and the longest side in px; see [SongCoverLoader]). The session is
 * exported, so a controller can set any artwork URI; anything else (file://, other providers, other MediaStore
 * tables, malformed song URIs) fails instead of being read with this app's permissions. Embedded artwork bytes
 * ([decodeBitmap]) go to [fallback].
 */
class SongArtBitmapLoader(
    private val loadCover: (songId: Long, sizePx: Int) -> Bitmap,
    private val fallback: BitmapLoader,
    private val executor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor()),
) : BitmapLoader {

    constructor(covers: SongCoverLoader, fallback: BitmapLoader, executor: ListeningExecutorService) :
        this({ songId, sizePx -> covers.load(songId, sizePx, sizePx) }, fallback, executor)

    override fun supportsMimeType(mimeType: String): Boolean = fallback.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = fallback.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val songId = uri.songIdOrNull()
            ?: return Futures.immediateFailedFuture(IllegalArgumentException("Not a MediaStore song URI: $uri"))
        return executor.submit<Bitmap> { loadCover(songId, COVER_SIZE) }
    }

    /** The ID of `content://media/external/audio/media/<numeric id>` (query ignored), else null. */
    private fun Uri.songIdOrNull(): Long? {
        val segments = pathSegments
        val matches = scheme == ContentResolver.SCHEME_CONTENT &&
            authority == MediaStore.AUTHORITY &&
            segments.size == MEDIA_SEGMENTS.size + 1 &&
            segments.take(MEDIA_SEGMENTS.size) == MEDIA_SEGMENTS
        if (!matches) return null
        return segments.last().takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }?.toLongOrNull()
    }

    private companion object {
        const val COVER_SIZE = 1024
        val MEDIA_SEGMENTS: List<String> = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI.pathSegments
    }
}
