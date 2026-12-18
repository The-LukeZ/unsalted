package com.thelukez.unsalted.data.repository

import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.playback.SavedQueue

/** [songs]`[i]` is the song of [queue]`.items[i]`. */
data class RestorableQueue(val queue: SavedQueue, val songs: List<Song>)

interface PlaybackStateRepository {
    /** Replaces the saved queue and playback state. */
    suspend fun save(queue: SavedQueue)

    /** Moves the saved position only. No-op when nothing is saved. */
    suspend fun savePosition(currentIndex: Int, positionMs: Long)

    suspend fun clear()

    /** The saved queue minus songs gone from the library, or null when nothing is left to restore. */
    suspend fun loadRestorable(): RestorableQueue?
}
