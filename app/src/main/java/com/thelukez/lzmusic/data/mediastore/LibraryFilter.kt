package com.thelukez.lzmusic.data.mediastore

import com.thelukez.lzmusic.data.db.SongEntity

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

    fun accepts(song: SongEntity): Boolean {
        if (song.durationMs > 0 && song.durationMs < minDurationMs) return false
        return folderPrefixes.none { song.relativePath.startsWith(it, ignoreCase = true) }
    }
}
