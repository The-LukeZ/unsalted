package com.thelukez.unsalted.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.di.DefaultDispatcher
import com.thelukez.unsalted.domain.model.SearchResults
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.model.indexOfSong
import com.thelukez.unsalted.domain.search.searchWords
import com.thelukez.unsalted.playback.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val QUERY_DEBOUNCE_MS = 150L

/**
 * [query] is the text as typed. [isBlank] means it has no words, so the screen shows a hint, not results.
 * [isSearching] means [results] still belong to an earlier query, so the screen must not call them final.
 * [favoriteIds] are the songs that show a heart.
 */
data class SearchUiState(
    val query: String = "",
    val results: SearchResults = SearchResults.Empty,
    val isBlank: Boolean = true,
    val isSearching: Boolean = false,
    val favoriteIds: Set<Long> = emptySet(),
)

/** [results] are the answer to the query with these [words]. */
private class Found(val words: List<String>, val results: SearchResults)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    repo: LibraryRepository,
    favorites: FavoritesRepository,
    private val player: PlayerConnection,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val query = MutableStateFlow("")

    /** Results of the latest query only: a newer query cancels the search of an older one. */
    private val found = query
        .debounce(QUERY_DEBOUNCE_MS)
        .map(::searchWords)
        .distinctUntilChanged()
        .flatMapLatest { words ->
            val results = if (words.isEmpty()) flowOf(SearchResults.Empty) else repo.search(words.joinToString(" "))
            results.map { Found(words, it) }
        }
        .flowOn(defaultDispatcher)

    val uiState: StateFlow<SearchUiState> = combine(
        query,
        found.onStart { emit(Found(emptyList(), SearchResults.Empty)) },
        favorites.favoriteIds,
    ) { text, found, favoriteIds ->
        val words = searchWords(text)
        val isBlank = words.isEmpty()
        SearchUiState(
            query = text,
            // A blank query hides the results of the previous one right away, before the debounce has passed.
            results = if (isBlank) SearchResults.Empty else found.results,
            isBlank = isBlank,
            isSearching = !isBlank && found.words != words,
            favoriteIds = favoriteIds,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(text: String) {
        query.value = text
    }

    /** Queues the song results and starts at [song]; does nothing when the song left the results meanwhile. */
    fun playSong(song: Song) {
        val songs = uiState.value.results.songs
        val index = songs.indexOfSong(song)
        if (index >= 0) player.playSongs(songs, index)
    }

    /** Plays [songs] from the first one, in the order given. */
    fun playSongs(songs: List<Song>) {
        if (songs.isNotEmpty()) player.playSongs(songs, 0)
    }

    /** Queues [songs] in the order given. */
    fun addToQueue(songs: List<Song>) {
        if (songs.isNotEmpty()) player.addToQueue(songs)
    }
}
