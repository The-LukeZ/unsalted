package com.thelukez.unsalted.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction

/** The saved playback row (null when nothing is saved) and the saved queue items, read together. */
data class SavedQueueSnapshot(
    val playback: SavedPlaybackEntity?,
    val items: List<SavedQueueItemEntity>,
)

@Dao
interface SavedQueueDao {
    @Query("DELETE FROM saved_queue_items")
    suspend fun deleteItems()

    @Query("DELETE FROM saved_playback")
    suspend fun deletePlayback()

    @Insert
    suspend fun insertPlayback(playback: SavedPlaybackEntity)

    @Insert
    suspend fun insertItems(items: List<SavedQueueItemEntity>)

    /** Replaces the whole saved queue and playback state in one transaction. */
    @Transaction
    suspend fun replace(playback: SavedPlaybackEntity, items: List<SavedQueueItemEntity>) {
        deleteItems()
        deletePlayback()
        insertPlayback(playback)
        insertItems(items)
    }

    /** Moves the saved position without touching the queue. No-op when nothing is saved. */
    @Query("UPDATE saved_playback SET currentIndex = :currentIndex, positionMs = :positionMs, savedAtMs = :nowMs WHERE id = 0")
    suspend fun updatePosition(currentIndex: Int, positionMs: Long, nowMs: Long)

    @Query("SELECT * FROM saved_playback WHERE id = 0")
    suspend fun playback(): SavedPlaybackEntity?

    @Query("SELECT * FROM saved_queue_items ORDER BY queueIndex")
    suspend fun items(): List<SavedQueueItemEntity>

    /**
     * The playback row and the queue items read in one transaction, so a [replace] landing in between cannot
     * pair the old row with new items.
     */
    @Transaction
    suspend fun snapshot(): SavedQueueSnapshot = SavedQueueSnapshot(playback(), items())

    @Transaction
    suspend fun clear() {
        deleteItems()
        deletePlayback()
    }
}
