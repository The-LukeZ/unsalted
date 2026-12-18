package com.thelukez.unsalted.domain.model

import kotlinx.serialization.Serializable

/** Number of songs in each automatic playlist (recently added, most played, recently played). */
const val AUTO_PLAYLIST_LIMIT = 100

/** Identifies one playlist: a built-in one or a user playlist. Serializable, so it can be a navigation argument. */
@Serializable
sealed interface PlaylistKey {
    /** The whole library, sorted by the stored song sort. Permanent and read-only. */
    @Serializable data object AllSongs : PlaylistKey

    @Serializable data object Favorites : PlaylistKey

    @Serializable data object RecentlyAdded : PlaylistKey

    @Serializable data object MostPlayed : PlaylistKey

    @Serializable data object RecentlyPlayed : PlaylistKey

    @Serializable data class User(val id: Long) : PlaylistKey
}

/** Songs can be added to user playlists and to Favorites. */
val PlaylistKey.canAdd: Boolean get() = this is PlaylistKey.User || this == PlaylistKey.Favorites

/** Songs can be removed from user playlists and from Favorites. */
val PlaylistKey.canRemove: Boolean get() = this is PlaylistKey.User || this == PlaylistKey.Favorites

/** Only user playlists have a manual order. */
val PlaylistKey.canReorder: Boolean get() = this is PlaylistKey.User

/** Automatic playlists are computed from the library and play history, and are read-only. */
val PlaylistKey.isAutomatic: Boolean
    get() = this == PlaylistKey.RecentlyAdded || this == PlaylistKey.MostPlayed || this == PlaylistKey.RecentlyPlayed

/**
 * One playlist for a list. [name] is null for built-in playlists (the UI shows a string resource) and
 * [createdAtMs] is 0 for them. [songCount] and [coverAlbumId] consider songs that are in the library only.
 */
data class PlaylistSummary(
    val key: PlaylistKey,
    val name: String?,
    val songCount: Int,
    val coverAlbumId: Long?,
    val createdAtMs: Long,
)
