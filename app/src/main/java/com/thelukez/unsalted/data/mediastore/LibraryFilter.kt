package com.thelukez.unsalted.data.mediastore

import com.thelukez.unsalted.data.db.SongEntity

/**
 * Decides which MediaStore songs enter the library.
 * A song with unknown length (durationMs <= 0) is always kept.
 * Excluded folders match whole path segments, case-insensitively.
 */
data class LibraryFilter(
    val minDurationMs: Long = 30_000L,
    val excludedFolders: Set<String> = emptySet(),
) {
    private val folderPrefixes: List<String> =
        excludedFolders.map { if (it.endsWith('/')) it else "$it/" }

    fun accepts(song: SongEntity): Boolean = rejectionReason(song) == null

    /** Why [song] is left out of the library, for the debug log; null when it is accepted. */
    fun rejectionReason(song: SongEntity): String? {
        if (song.durationMs > 0 && song.durationMs < minDurationMs) {
            return "duration ${song.durationMs} ms < $minDurationMs ms"
        }
        val folder = folderPrefixes.firstOrNull { song.relativePath.startsWith(it, ignoreCase = true) }
        return folder?.let { "folder $it" }
    }
}
