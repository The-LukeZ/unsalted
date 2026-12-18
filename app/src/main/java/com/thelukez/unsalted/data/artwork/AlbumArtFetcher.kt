package com.thelukez.unsalted.data.artwork

import android.content.ContentResolver
import android.content.ContentUris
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
 * Coil model for an album's cover, loaded from MediaStore's album thumbnail, which MediaStore builds from one
 * song of the album. For album views only; a song's own cover is [SongArt]. [version] comes from
 * [ArtworkVersions]: a new version is a new model, so images on screen load the edited cover.
 */
data class AlbumArt(val albumId: Long, val version: Int = 0)

/**
 * Loads [AlbumArt] with [ContentResolver.loadThumbnail]. Missing art throws
 * (FileNotFoundException/IOException), which Coil turns into the error state.
 */
class AlbumArtFetcher(
    private val data: AlbumArt,
    private val options: Options,
    private val resolver: ContentResolver,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val uri = ContentUris.withAppendedId(
            MediaStore.Audio.Albums.getContentUri(MediaStore.VOLUME_EXTERNAL),
            data.albumId,
        )
        val width = options.size.width.pxOrElse { DEFAULT_SIZE_PX }
        val height = options.size.height.pxOrElse { DEFAULT_SIZE_PX }
        val bitmap = resolver.loadThumbnail(uri, Size(width, height), null)
        return ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<AlbumArt> {
        override fun create(data: AlbumArt, options: Options, imageLoader: ImageLoader): Fetcher =
            AlbumArtFetcher(data, options, options.context.contentResolver)
    }

    private companion object {
        const val DEFAULT_SIZE_PX = 512
    }
}

/** The version makes an edited cover a cache miss instead of the old bitmap. */
class AlbumArtKeyer : Keyer<AlbumArt> {
    override fun key(data: AlbumArt, options: Options): String = "album-art:${data.albumId}:${data.version}"
}
