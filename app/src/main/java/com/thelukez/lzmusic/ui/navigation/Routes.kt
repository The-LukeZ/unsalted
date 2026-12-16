package com.thelukez.lzmusic.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.thelukez.lzmusic.domain.model.PlaylistKey
import kotlinx.serialization.Serializable

// Keys are kept as objects, so an empty artistKey (Unknown artist) and paths with "/" or "%" need no encoding.

@Serializable
data object LibraryRoute : NavKey

@Serializable
data class AlbumRoute(val albumId: Long) : NavKey

@Serializable
data class ArtistRoute(val artistKey: String) : NavKey

@Serializable
data class FolderRoute(val path: String) : NavKey

@Serializable
data class PlaylistRoute(val key: PlaylistKey) : NavKey

@Serializable
data object SearchRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

/** The tag editor; [draftKey] points at the selected song IDs in [com.thelukez.lzmusic.ui.tags.TagEditDrafts]. */
@Serializable
data class TagEditorRoute(val draftKey: Long) : NavKey
