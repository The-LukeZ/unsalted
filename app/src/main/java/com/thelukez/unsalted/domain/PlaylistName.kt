package com.thelukez.unsalted.domain

const val PLAYLIST_NAME_MAX = 100

enum class PlaylistNameError { Blank, TooLong, Duplicate }

sealed interface NameCheck {
    /** [name] is the trimmed name to store. */
    data class Ok(val name: String) : NameCheck

    data class Invalid(val error: PlaylistNameError) : NameCheck
}

/**
 * Validates a playlist name: trimmed, not blank, at most [PLAYLIST_NAME_MAX] characters, and unique
 * ignoring case among [existingNames] (playlist id to name). [exceptId] is the playlist being renamed.
 */
fun checkPlaylistName(raw: String, existingNames: Map<Long, String>, exceptId: Long? = null): NameCheck {
    val name = raw.trim()
    if (name.isEmpty()) return NameCheck.Invalid(PlaylistNameError.Blank)
    if (name.length > PLAYLIST_NAME_MAX) return NameCheck.Invalid(PlaylistNameError.TooLong)
    val taken = existingNames.any { (id, other) -> id != exceptId && other.trim().equals(name, ignoreCase = true) }
    return if (taken) NameCheck.Invalid(PlaylistNameError.Duplicate) else NameCheck.Ok(name)
}
