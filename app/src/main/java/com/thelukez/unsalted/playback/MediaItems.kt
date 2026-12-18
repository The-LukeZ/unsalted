package com.thelukez.unsalted.playback

import android.content.ContentUris
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.domain.model.Song

const val KEY_ALBUM_ID = "com.thelukez.unsalted.ALBUM_ID"
const val KEY_ARTIST_KEY = "com.thelukez.unsalted.ARTIST_KEY"

fun songUri(songId: Long): Uri =
    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)

/**
 * The song's own cover: the song's MediaStore URI, loaded by [SongArtBitmapLoader]. A non-zero [version]
 * (see [com.thelukez.unsalted.data.artwork.ArtworkVersions]) is appended as `?v=` so artwork caches keyed by URI
 * load an edited cover; the loader ignores it.
 */
fun songArtUri(songId: Long, version: Int = 0): Uri {
    val uri = songUri(songId)
    return if (version == 0) uri else uri.buildUpon().appendQueryParameter("v", version.toString()).build()
}

fun Song.toMediaItem(artworkVersion: Int = 0): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setAlbumArtist(albumArtist)
        .setTrackNumber(trackNumber)
        .setDiscNumber(discNumber)
        .setRecordingYear(year)
        .setGenre(genre)
        .setDurationMs(durationMs)
        .setArtworkUri(songArtUri(id, artworkVersion))
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setExtras(Bundle().apply {
            putLong(KEY_ALBUM_ID, albumId)
            putString(KEY_ARTIST_KEY, artistKey)
        })
        .build()
    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(songUri(id))
        .setMediaMetadata(metadata)
        .build()
}

/** Null for items that are not library songs (non-numeric media ID). */
fun MediaItem.toQueueItem(): QueueItem? {
    val meta = mediaMetadata
    return QueueItem(
        songId = mediaId.toLongOrNull() ?: return null,
        title = meta.title?.toString().orEmpty(),
        artist = meta.artist?.toString(),
        album = meta.albumTitle?.toString(),
        albumId = meta.extras?.getLong(KEY_ALBUM_ID) ?: 0L,
        artistKey = meta.extras?.getString(KEY_ARTIST_KEY).orEmpty(),
        durationMs = meta.durationMs ?: 0L,
    )
}

/** Controllers send items without a URI; the service adds it back. Non-numeric media IDs pass through. */
fun MediaItem.withPlayableUri(): MediaItem {
    if (localConfiguration != null) return this
    val id = mediaId.toLongOrNull() ?: return this
    return buildUpon().setUri(songUri(id)).build()
}
