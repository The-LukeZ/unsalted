package com.thelukez.unsalted.domain.model

/** What a search found, each group already in display order. */
data class SearchResults(
    val artists: List<Artist>,
    val albums: List<Album>,
    val songs: List<Song>,
) {
    companion object {
        val Empty = SearchResults(emptyList(), emptyList(), emptyList())
    }
}
