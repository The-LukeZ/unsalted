package com.thelukez.unsalted.ui.tags

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands the songs selected for the tag editor to its route, which carries only a key. Kept in memory:
 * after process death the key finds nothing and the editor closes.
 */
@Singleton
class TagEditDrafts @Inject constructor() {
    private val nextKey = AtomicLong(1)
    private val drafts = ConcurrentHashMap<Long, List<Long>>()

    /** Stores [songIds] and returns the key to open the editor with. */
    fun put(songIds: List<Long>): Long {
        val key = nextKey.getAndIncrement()
        drafts[key] = songIds.toList()
        return key
    }

    /** The song IDs stored under [key], or null when there are none (for example after process death). */
    fun get(key: Long): List<Long>? = drafts[key]
}
