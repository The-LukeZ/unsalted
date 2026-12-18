package com.thelukez.unsalted.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.toggleOrLog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The one path from a song options sheet to the favorites. A database failure is logged, not thrown, like the
 * heart in Now Playing and the notification button.
 */
@HiltViewModel
class FavoriteToggleViewModel @Inject constructor(
    private val favorites: FavoritesRepository,
) : ViewModel() {
    fun toggle(songId: Long) {
        viewModelScope.launch { favorites.toggleOrLog(songId) }
    }
}

/**
 * Flips a song's favorite state. Provided once by [ProvideFavoriteToggle] at the app root, so every song row that
 * opens the options sheet gets the favorite row without each screen wiring it. Null (the default, for example
 * in previews and tests that do not provide it) hides the row.
 */
val LocalToggleFavorite = staticCompositionLocalOf<((songId: Long) -> Unit)?> { null }

@Composable
fun ProvideFavoriteToggle(content: @Composable () -> Unit) {
    val viewModel: FavoriteToggleViewModel = hiltViewModel()
    val toggle = remember(viewModel) { viewModel::toggle }
    CompositionLocalProvider(LocalToggleFavorite provides toggle, content = content)
}
