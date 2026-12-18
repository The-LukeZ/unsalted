package com.thelukez.unsalted.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * A hearted song. No foreign key to `songs`: a song that disappears in a sync and comes back
 * keeps its heart.
 */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val songId: Long,
    val addedAtMs: Long,
)
