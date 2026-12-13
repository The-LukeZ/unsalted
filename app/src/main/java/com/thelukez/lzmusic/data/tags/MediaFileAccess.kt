package com.thelukez.lzmusic.data.tags

import java.io.File

/**
 * Access to the original audio file of a song, addressed by its MediaStore ID. Every method throws
 * [java.io.IOException] on failure. Only [SafeTagWriter] and [EditRecovery] may call [writeBack].
 */
interface MediaFileAccess {
    /** Copies the song's bytes to [target], replacing it. */
    fun copyTo(songId: Long, target: File)

    /** Replaces the song's bytes with those of [source] and syncs them to storage. */
    fun writeBack(source: File, songId: Long)

    /** Lowercase hex SHA-256 of the song's current bytes. */
    fun sha256Of(songId: Long): String

    /** Sets the song's display name and returns the one MediaStore reports afterwards (it may adjust it). */
    fun rename(songId: Long, newDisplayName: String): String

    /** The song's file path from MediaStore, or null when it has none. */
    fun absolutePath(songId: Long): String?
}
