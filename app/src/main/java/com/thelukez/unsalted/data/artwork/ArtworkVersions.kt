package com.thelukez.unsalted.data.artwork

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Cover edit counts by song ID and by album ID; IDs never edited are absent (version 0). */
data class CoverVersions(val songs: Map<Long, Int> = emptyMap(), val albums: Map<Long, Int> = emptyMap()) {
    fun song(songId: Long): Int = songs[songId] ?: 0
    fun album(albumId: Long): Int = albums[albumId] ?: 0
}

/**
 * How often each song's and album's cover was edited in this process. The song version goes into the song's Coil
 * model and cache key ([SongArt]), its palette color and the player's artwork URI; the album version into
 * [AlbumArt]. So caches keyed by ID alone do not keep showing the old cover, and images already on screen load
 * again. In memory only: after a restart every cache starts empty.
 */
@Singleton
class ArtworkVersions @Inject constructor() {
    private val _versions = MutableStateFlow(CoverVersions())

    val versions: StateFlow<CoverVersions> = _versions.asStateFlow()

    /** One update for a whole edit batch: the songs whose cover was written and their albums. */
    fun coversEdited(songIds: Collection<Long>, albumIds: Collection<Long>) {
        _versions.update { current ->
            CoverVersions(
                songs = current.songs + songIds.distinct().map { it to current.song(it) + 1 },
                albums = current.albums + albumIds.distinct().map { it to current.album(it) + 1 },
            )
        }
    }

    fun songVersion(songId: Long): Int = _versions.value.song(songId)

    fun albumVersion(albumId: Long): Int = _versions.value.album(albumId)
}
