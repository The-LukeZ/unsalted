package com.thelukez.unsalted.data.db

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** A user playlist. Automatic playlists (recently added, most played, ...) are not stored. */
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * One song in a playlist. Cascades with the playlist, but has no foreign key to `songs`: an entry
 * whose song vanished in a sync stays (hidden) and reappears in its old slot if the song returns.
 * [position] values are ascending but not necessarily contiguous.
 */
@Entity(
    tableName = "playlist_entries",
    primaryKeys = ["playlistId", "songId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("songId")],
)
data class PlaylistEntryEntity(
    val playlistId: Long,
    val songId: Long,
    val position: Int,
    val addedAtMs: Long,
)

/** Play history of one song. No foreign key to `songs`, so sync never removes it. */
@Entity(tableName = "play_stats")
data class PlayStatsEntity(
    @PrimaryKey val songId: Long,
    val playCount: Int,
    val lastPlayedAtMs: Long,
)
