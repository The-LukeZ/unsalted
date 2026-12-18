package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.repository.PlaybackStateRepository
import com.thelukez.unsalted.data.repository.RestorableQueue
import com.thelukez.unsalted.domain.playback.SavedQueue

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
