package com.thelukez.unsalted.domain.sort

import com.thelukez.unsalted.domain.model.Album
import com.thelukez.unsalted.domain.model.Artist
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.text.normalizeKey

enum class SongSortField { Title, Artist, Album, DateAdded, Duration }

enum class AlbumSortField { Title, Artist, Year, DateAdded }

enum class ArtistSortField { Name, SongCount, AlbumCount }

enum class PlaylistSortField { Name, DateCreated }

/**
 * A sort field and direction. Ties always break ascending, whatever [descending] says.
 * Date fields default to descending (newest first); every other field defaults to ascending.
 */
data class SortOrder<F : Enum<F>>(val field: F, val descending: Boolean = field.isDateField())

/** True for the fields ordered by a date (date added, date created), where descending means newest first. */
fun Enum<*>.isDateField(): Boolean =
    this == SongSortField.DateAdded || this == AlbumSortField.DateAdded || this == PlaylistSortField.DateCreated

/**
 * Switches to [newField]. Direction carries over between fields of the same kind; moving between a date field
 * and a non-date field resets to the new field's default (so Date added always starts newest first).
 */
fun <F : Enum<F>> SortOrder<F>.withField(newField: F): SortOrder<F> =
    if (field.isDateField() == newField.isDateField()) copy(field = newField) else SortOrder(newField)

/** True when the list is ordered by a name (title, artist, album), so an alphabet index makes sense. */
fun SortOrder<*>.isNameSort(): Boolean = when (field) {
    SongSortField.Title, SongSortField.Artist, SongSortField.Album,
    AlbumSortField.Title, AlbumSortField.Artist,
    ArtistSortField.Name,
    PlaylistSortField.Name -> true
    else -> false
}

/**
 * Orders by [value] (reversed when [descending]), with [unknown] items always last. Ties, and unknowns among
 * themselves, fall back to [tieBreak], which is always ascending.
 */
private fun <T> comparator(
    descending: Boolean,
    unknown: (T) -> Boolean = { false },
    tieBreak: Comparator<T>,
    value: Comparator<T>,
): Comparator<T> = Comparator { a, b ->
    val unknownA = unknown(a)
    val unknownB = unknown(b)
    when {
        unknownA != unknownB -> if (unknownA) 1 else -1
        unknownA -> tieBreak.compare(a, b)
        else -> {
            val byValue = if (descending) value.compare(b, a) else value.compare(a, b)
            if (byValue != 0) byValue else tieBreak.compare(a, b)
        }
    }
}

private val SongTieBreak: Comparator<Song> = compareBy<Song>({ it.titleKey }, { it.id })
private val AlbumTieBreak: Comparator<Album> = compareBy<Album>({ it.titleKey }, { it.id })
private val ArtistTieBreak: Comparator<Artist> = compareBy<Artist> { it.key }
private val PlaylistTieBreak: Comparator<PlaylistSummary> =
    compareBy<PlaylistSummary>({ it.nameKey() }, { it.userId() })

private fun PlaylistSummary.nameKey() = normalizeKey(name.orEmpty())

private fun PlaylistSummary.userId() = (key as? PlaylistKey.User)?.id ?: 0L

@JvmName("applySongSort")
fun List<Song>.applySort(order: SortOrder<SongSortField>): List<Song> {
    val desc = order.descending
    val cmp = when (order.field) {
        SongSortField.Title -> comparator(desc, tieBreak = SongTieBreak, value = compareBy { it.titleKey })
        SongSortField.Artist ->
            comparator(desc, { it.artistKey.isEmpty() }, SongTieBreak, compareBy { it.artistKey })
        SongSortField.Album ->
            comparator(desc, { it.albumKey.isEmpty() }, SongTieBreak, compareBy { it.albumKey })
        SongSortField.DateAdded -> comparator(desc, tieBreak = SongTieBreak, value = compareBy { it.dateAddedSec })
        SongSortField.Duration -> comparator(desc, tieBreak = SongTieBreak, value = compareBy { it.durationMs })
    }
    return sortedWith(cmp)
}

@JvmName("applyAlbumSort")
fun List<Album>.applySort(order: SortOrder<AlbumSortField>): List<Album> {
    val desc = order.descending
    val cmp = when (order.field) {
        AlbumSortField.Title ->
            comparator(desc, { it.titleKey.isEmpty() }, AlbumTieBreak, compareBy { it.titleKey })
        AlbumSortField.Artist ->
            comparator(desc, { it.artistKey.isEmpty() }, AlbumTieBreak, compareBy { it.artistKey })
        AlbumSortField.Year ->
            comparator(desc, { it.year == null }, AlbumTieBreak, compareBy { it.year })
        AlbumSortField.DateAdded ->
            comparator(desc, tieBreak = AlbumTieBreak, value = compareBy { it.latestDateAddedSec })
    }
    return sortedWith(cmp)
}

@JvmName("applyArtistSort")
fun List<Artist>.applySort(order: SortOrder<ArtistSortField>): List<Artist> {
    val desc = order.descending
    val cmp = when (order.field) {
        ArtistSortField.Name ->
            comparator(desc, { it.key.isEmpty() }, ArtistTieBreak, compareBy { it.key })
        ArtistSortField.SongCount -> comparator(desc, tieBreak = ArtistTieBreak, value = compareBy { it.songCount })
        ArtistSortField.AlbumCount -> comparator(desc, tieBreak = ArtistTieBreak, value = compareBy { it.albumCount })
    }
    return sortedWith(cmp)
}

/** Sorts user playlists; the name is compared by its [normalizeKey]. */
@JvmName("applyPlaylistSort")
fun List<PlaylistSummary>.applySort(order: SortOrder<PlaylistSortField>): List<PlaylistSummary> {
    val desc = order.descending
    val cmp = when (order.field) {
        PlaylistSortField.Name -> comparator(desc, tieBreak = PlaylistTieBreak, value = compareBy { it.nameKey() })
        PlaylistSortField.DateCreated ->
            comparator(desc, tieBreak = PlaylistTieBreak, value = compareBy { it.createdAtMs })
    }
    return sortedWith(cmp)
}
