package com.thelukez.unsalted.domain.search

import com.thelukez.unsalted.domain.text.normalizeKey

/** The words of a search box text: normalized, split on spaces, blanks dropped. Empty for a blank query. */
fun searchWords(raw: String): List<String> = normalizeKey(raw).split(' ').filter { it.isNotEmpty() }

/** True when every word of [words] is a substring of [text]. Different words may match different parts of [text]. */
fun matchesAllWords(text: String, words: List<String>): Boolean = words.all { it in text }

/**
 * Orders matches: 0 when [nameKey] starts with [query], 1 when a space-separated word of it does, else 2.
 * [query] is the whole normalized query.
 */
fun matchRank(nameKey: String, query: String): Int = when {
    nameKey.startsWith(query) -> 0
    nameKey.split(' ').any { it.startsWith(query) } -> 1
    else -> 2
}

/**
 * Sorts by [rank], then by [tieBreak]. [rank] runs once per item, not once per comparison, which matters
 * for [matchRank] since it splits the name.
 */
fun <T> List<T>.sortedByRank(rank: (T) -> Int, tieBreak: Comparator<T>): List<T> {
    val ranks = IntArray(size) { rank(this[it]) }
    return indices.sortedWith { a, b ->
        val byRank = ranks[a].compareTo(ranks[b])
        if (byRank != 0) byRank else tieBreak.compare(this[a], this[b])
    }.map { this[it] }
}
