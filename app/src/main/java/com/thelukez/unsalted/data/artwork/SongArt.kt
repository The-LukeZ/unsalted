package com.thelukez.unsalted.data.artwork

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse

/**
 * Coil model for one song's own cover. [version] comes from [ArtworkVersions]: a new version is a new model, so
 * images on screen load the edited cover.
 */
data class SongArt(val songId: Long, val version: Int = 0)

/**
 * Loads a song's own cover: the picture embedded in its file, decoded sampled to the requested size, else
 * MediaStore's thumbnail of that song (which also finds folder art such as cover.jpg). Never the album's
 * thumbnail: MediaStore builds that from one song of the album, so it shows that song's cover for all of them.
 * The embedded picture is read fresh, so an edited cover shows even when MediaStore's thumbnail cache is stale.
 */
class SongCoverLoader(
    private val embeddedPicture: (Uri) -> ByteArray?,
    private val thumbnail: (Uri, Size) -> Bitmap,
) {
    constructor(context: Context) : this(
        embeddedPicture = { uri ->
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                retriever.embeddedPicture
            }
        },
        thumbnail = { uri, size -> context.contentResolver.loadThumbnail(uri, size, null) },
    )

    /** Blocking. Throws (FileNotFoundException/IOException) when the song has no cover at all. */
    fun load(songId: Long, width: Int, height: Int): Bitmap {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
        val bytes = try {
            embeddedPicture(uri)
        } catch (e: Exception) {
            // setDataSource throws IllegalArgumentException/RuntimeException for files it cannot open, and close()
            // can throw IOException after a good read: either way fall back to the thumbnail.
            null
        }
        return bytes?.let { decodeSampled(it, width, height) } ?: thumbnail(uri, Size(width, height))
    }

    private fun decodeSampled(bytes: ByteArray, width: Int, height: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, width, height)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private companion object {
        /** The largest power of two that keeps both sides at least the requested size. */
        fun sampleSize(width: Int, height: Int, requestedWidth: Int, requestedHeight: Int): Int {
            var sample = 1
            while (width / (sample * 2) >= requestedWidth && height / (sample * 2) >= requestedHeight) sample *= 2
            return sample
        }
    }
}

/** Loads [SongArt] with [SongCoverLoader]. Missing art throws, which Coil turns into the error state. */
class SongArtFetcher(
    private val data: SongArt,
    private val options: Options,
    private val loader: SongCoverLoader,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val width = options.size.width.pxOrElse { DEFAULT_SIZE_PX }
        val height = options.size.height.pxOrElse { DEFAULT_SIZE_PX }
        // Coil runs fetchers on its IO fetcher dispatcher.
        val bitmap = loader.load(data.songId, width, height)
        return ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val loader: SongCoverLoader) : Fetcher.Factory<SongArt> {
        override fun create(data: SongArt, options: Options, imageLoader: ImageLoader): Fetcher =
            SongArtFetcher(data, options, loader)
    }

    private companion object {
        const val DEFAULT_SIZE_PX = 512
    }
}

/** The version makes an edited cover a cache miss instead of the old bitmap. */
class SongArtKeyer : Keyer<SongArt> {
    override fun key(data: SongArt, options: Options): String = "song-art:${data.songId}:${data.version}"
}
