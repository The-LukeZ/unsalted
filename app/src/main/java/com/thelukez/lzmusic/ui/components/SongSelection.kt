package com.thelukez.lzmusic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.thelukez.lzmusic.domain.model.Song

/** The selected songs in the order of [songs], not the order they were tapped in. Ids not in [songs] are skipped. */
fun selectedInListOrder(songs: List<Song>, ids: Set<Long>): List<Song> = songs.filter { it.id in ids }

/** [ids] without the songs that are not in [songs] any more. */
fun pruneSelection(ids: Set<Long>, songs: List<Song>): Set<Long> {
    if (ids.isEmpty()) return ids
    val present = songs.mapTo(HashSet(songs.size)) { it.id }
    return ids.filterTo(LinkedHashSet()) { it in present }
}

/**
 * The songs picked in a list. Selection mode is on while at least one song is selected, so it ends when the
 * last song is deselected.
 */
@Stable
class SongSelection(initial: Set<Long> = emptySet()) {
    var ids: Set<Long> by mutableStateOf(initial)
        private set

    val isActive: Boolean get() = ids.isNotEmpty()

    /** Starts selection mode with [id] as the first song. */
    fun start(id: Long) {
        ids = setOf(id)
    }

    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun selectAll(songs: List<Song>) {
        ids = songs.mapTo(LinkedHashSet(songs.size)) { it.id }
    }

    fun clear() {
        ids = emptySet()
    }

    /** Drops the selected songs that are not in [songs] any more. */
    fun prune(songs: List<Song>) {
        val kept = pruneSelection(ids, songs)
        if (kept.size != ids.size) ids = kept
    }

    companion object {
        val Saver: Saver<SongSelection, Any> = listSaver<SongSelection, Long>(
            save = { it.ids.toList() },
            restore = { SongSelection(it.toSet()) },
        )
    }
}

/** A [SongSelection] that survives rotation and drops songs that leave [songs]. */
@Composable
fun rememberSongSelection(songs: List<Song>): SongSelection {
    val selection = rememberSaveable(saver = SongSelection.Saver) { SongSelection() }
    LaunchedEffect(songs) { selection.prune(songs) }
    return selection
}
