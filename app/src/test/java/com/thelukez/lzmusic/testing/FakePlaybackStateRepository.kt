package com.thelukez.lzmusic.testing

import com.thelukez.lzmusic.data.repository.PlaybackStateRepository
import com.thelukez.lzmusic.data.repository.RestorableQueue
import com.thelukez.lzmusic.domain.playback.SavedQueue

/** Records what was saved; [loadResult] is what [loadRestorable] returns, unless [loadError] is set: then it throws that. */
class FakePlaybackStateRepository(var loadResult: RestorableQueue? = null) : PlaybackStateRepository {
    var loadError: Exception? = null
    var loads = 0
        private set
    val saved = mutableListOf<SavedQueue>()
    val positions = mutableListOf<Pair<Int, Long>>()
    var clears = 0
        private set

    override suspend fun save(queue: SavedQueue) {
        saved += queue
    }

    override suspend fun savePosition(currentIndex: Int, positionMs: Long) {
        positions += currentIndex to positionMs
    }

    override suspend fun clear() {
        clears++
    }

    override suspend fun loadRestorable(): RestorableQueue? {
        loads++
        loadError?.let { throw it }
        return loadResult
    }
}
