package com.thelukez.unsalted.data.tags

import java.io.File

/**
 * Access to the original audio file of a song, addressed by its MediaStore ID. Every method throws
 * [java.io.IOException] on failure. Only [SafeTagWriter] and [EditRecovery] may call [writeBack].
 */
interface MediaFileAccess {
    /**
     * Copies the song's bytes to [target], replacing it, and syncs [target] to storage. The same read also
     * writes them to [unsyncedCopy] when given, without a sync.
     */
    fun copyTo(songId: Long, target: File, unsyncedCopy: File? = null)

    /**
     * Replaces the song's bytes with those of [source] and syncs them to storage. Returns the lowercase hex
     * SHA-256 of the bytes it read from [source] and wrote.
     */
    fun writeBack(source: File, songId: Long): String

    /** Lowercase hex SHA-256 of the song's current bytes. */
    fun sha256Of(songId: Long): String

    /** Sets the song's display name and returns the one MediaStore reports afterwards (it may adjust it). */
    fun rename(songId: Long, newDisplayName: String): String

    /** The song's file path from MediaStore, or null when it has none. */
    fun absolutePath(songId: Long): String?

    /**
     * True when MediaStore still has a row for the song, including one that is trashed or pending (those are hidden
     * from a plain query). False only when the song is gone for good. Throws [java.io.IOException] when MediaStore
     * cannot answer, so the caller never mistakes an unreachable provider for a missing song.
     */
    fun hasRow(songId: Long): Boolean
}
