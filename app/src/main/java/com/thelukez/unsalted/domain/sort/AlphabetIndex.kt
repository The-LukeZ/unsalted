package com.thelukez.unsalted.domain.sort

import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Song

/** The section letter of a normalized sort key: `A`..`Z` for a key starting with a letter, else `#`. */
fun sectionLetter(key: String): Char {
    val first = key.firstOrNull() ?: return '#'
    return if (first in 'a'..'z') first.uppercaseChar() else '#'
}

/**
 * The first list index of each section letter, in list order, so a descending list gives Z first.
 * A letter that shows up again later (e.g. `#` for unknowns at the end) keeps its first index.
 */
fun alphabetSections(keys: List<String>): List<Pair<Char, Int>> {
    val firstIndex = LinkedHashMap<Char, Int>()
    keys.forEachIndexed { index, key -> firstIndex.putIfAbsent(sectionLetter(key), index) }
    return firstIndex.map { it.key to it.value }
}

/** The key the list is sorted by for a name [field]. Other fields have no alphabet index and give "". */
fun Song.sortKey(field: SongSortField): String = when (field) {
    SongSortField.Title -> titleKey
    SongSortField.Artist -> artistKey
    SongSortField.Album -> albumKey
    SongSortField.DateAdded, SongSortField.Duration -> ""
}

/** The key the list is sorted by for a name [field]. Other fields have no alphabet index and give "". */
fun Album.sortKey(field: AlbumSortField): String = when (field) {
    AlbumSortField.Title -> titleKey
    AlbumSortField.Artist -> artistKey
    AlbumSortField.Year, AlbumSortField.DateAdded -> ""
}
