package com.thelukez.unsalted.ui.playlist

import android.content.Context
import android.content.res.Resources
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.R
import com.thelukez.unsalted.data.repository.AddResult
import com.thelukez.unsalted.data.repository.CreateResult
import com.thelukez.unsalted.data.repository.PlaylistRepository
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.model.PlaylistKey
import com.thelukez.unsalted.domain.model.PlaylistSummary
import com.thelukez.unsalted.ui.components.SheetRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistPickerViewModel @Inject constructor(
    private val repo: PlaylistRepository,
) : ViewModel() {
    /** User playlists by name, ignoring case. */
    val userPlaylists: StateFlow<List<PlaylistSummary>> = repo.userPlaylists
        .map { list -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.orEmpty() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Adds the songs to [key]; [playlistName] is only passed back for the toast. */
    fun add(key: PlaylistKey, playlistName: String, songIds: List<Long>, onResult: (PickResult) -> Unit) =
        write(onResult) { PickResult.Added(playlistName, repo.add(key, songIds)) }

    /** Creates the playlist and fills it in one transaction; an invalid name adds nothing. */
    fun createAndAdd(name: String, songIds: List<Long>, onResult: (PickResult) -> Unit) = write(onResult) {
        when (val result = repo.create(name, songIds)) {
            is CreateResult.Created -> PickResult.Added(name.trim(), AddResult(added = songIds.distinct().size, alreadyThere = 0))
            is CreateResult.Invalid -> PickResult.InvalidName(result.error)
        }
    }

    /**
     * Runs [block] in [viewModelScope], so closing the sheet or leaving the screen does not cancel a write
     * halfway. A database failure (the playlist was deleted meanwhile, disk full) becomes [PickResult.Failed]
     * instead of a crash. [onResult] runs on the main thread.
     */
    private fun write(onResult: (PickResult) -> Unit, block: suspend () -> PickResult) {
        viewModelScope.launch {
            val result = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not add songs to the playlist", e)
                PickResult.Failed
            }
            onResult(result)
        }
    }

    private companion object {
        const val TAG = "PlaylistPicker"
    }
}

/** What happened after the user picked a playlist. */
sealed interface PickResult {
    data class Added(val playlistName: String, val result: AddResult) : PickResult

    /** Only when another playlist took the name after the dialog checked it. */
    data class InvalidName(val error: PlaylistNameError) : PickResult

    data object Failed : PickResult
}

/** "Added N songs to X", plus ", M already there" when some songs were in the playlist already. */
fun addedToPlaylistMessage(resources: Resources, playlistName: String, added: Int, alreadyThere: Int): String {
    val base = resources.getQuantityString(R.plurals.playlist_added, added, added, playlistName)
    return if (alreadyThere > 0) resources.getString(R.string.playlist_added_with_existing, base, alreadyThere) else base
}

/**
 * Returns the function that opens the playlist picker for a list of song ids (nothing happens for an empty
 * list), and emits the picker while it is open. After the songs are added a toast tells how many, and
 * [onAdded] runs, so a screen can leave selection mode.
 */
@Composable
fun rememberAddToPlaylist(onAdded: () -> Unit = {}): (songIds: List<Long>) -> Unit {
    // The application context: the toast may come after the screen that asked is gone.
    val context = LocalContext.current.applicationContext
    val currentOnAdded by rememberUpdatedState(onAdded)
    var pending by remember { mutableStateOf<List<Long>?>(null) }

    pending?.let { songIds ->
        val viewModel: PlaylistPickerViewModel = hiltViewModel()
        // The sheet leaves composition at once, so the work runs in the ViewModel and reports back here.
        val onResult: (PickResult) -> Unit = { result ->
            showResult(context, result)
            if (result is PickResult.Added) currentOnAdded()
        }
        PlaylistPickerSheet(
            userPlaylists = viewModel.userPlaylists.collectAsStateWithLifecycle().value,
            onPick = { key, name ->
                pending = null
                viewModel.add(key, name, songIds, onResult)
            },
            onCreate = { name ->
                pending = null
                viewModel.createAndAdd(name, songIds, onResult)
            },
            onDismiss = { pending = null },
        )
    }
    return { songIds -> if (songIds.isNotEmpty()) pending = songIds }
}

private fun showResult(context: Context, result: PickResult) {
    val text = when (result) {
        is PickResult.Added ->
            addedToPlaylistMessage(context.resources, result.playlistName, result.result.added, result.result.alreadyThere)
        is PickResult.InvalidName -> playlistNameErrorText(context.resources, result.error)
        PickResult.Failed -> context.getString(R.string.playlist_add_failed)
    }
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

/**
 * Bottom sheet that lists "New playlist", Favorites and the user playlists. [onPick] gets the playlist and the
 * name to show in the toast; [onCreate] gets the typed name of a new playlist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistPickerSheet(
    userPlaylists: List<PlaylistSummary>,
    onPick: (PlaylistKey, String) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var showNameDialog by rememberSaveable { mutableStateOf(false) }
    val favoritesName = stringResource(R.string.playlist_favorites)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.add_to_playlist),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn {
            item(key = "new") { SheetRow(R.drawable.ic_queue_add, R.string.new_playlist) { showNameDialog = true } }
            item(key = "favorites") {
                SheetRow(R.drawable.ic_favorite, R.string.playlist_favorites) { onPick(PlaylistKey.Favorites, favoritesName) }
            }
            items(userPlaylists, key = { it.key.toString() }) { playlist ->
                val name = playlist.name.orEmpty()
                ListItem(
                    headlineContent = { Text(name) },
                    supportingContent = {
                        Text(pluralStringResource(R.plurals.song_count, playlist.songCount, playlist.songCount))
                    },
                    leadingContent = { Icon(painterResource(R.drawable.ic_queue_music), contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onPick(playlist.key, name) },
                )
            }
        }
    }
    if (showNameDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.new_playlist),
            initial = "",
            existingNames = userPlaylists.mapNotNull { p -> (p.key as? PlaylistKey.User)?.let { it.id to p.name.orEmpty() } }.toMap(),
            exceptId = null,
            onConfirm = onCreate,
            onDismiss = { showNameDialog = false },
        )
    }
}
