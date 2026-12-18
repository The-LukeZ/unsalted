package com.thelukez.unsalted.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * One slot of the saved playback queue. No foreign key to `songs`: a song that vanished in a sync is
 * skipped on restore. [shuffleRank] is the item's place in the shuffle order, -1 when shuffle is off.
 */
@Entity(tableName = "saved_queue_items")
data class SavedQueueItemEntity(
    @PrimaryKey val queueIndex: Int,
    val songId: Long,
    val userQueued: Boolean,
    val shuffleRank: Int,
)

/**
 * The single row (id 0) describing where playback stood. [repeatMode] is `RepeatMode.ordinal`
 * (domain enum), never a `Player.REPEAT_MODE_*` constant: their numbering differs.
 */
@Entity(tableName = "saved_playback")
data class SavedPlaybackEntity(
    @PrimaryKey val id: Int = 0,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
    val savedAtMs: Long,
)
