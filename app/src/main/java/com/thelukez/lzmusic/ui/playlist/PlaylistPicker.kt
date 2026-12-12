package com.thelukez.lzmusic.ui.playlist

import android.content.Context
import android.content.res.Resources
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.data.repository.AddResult
import com.thelukez.lzmusic.data.repository.CreateResult
import com.thelukez.lzmusic.data.repository.PlaylistRepository
import com.thelukez.lzmusic.domain.model.PlaylistKey
import com.thelukez.lzmusic.domain.model.PlaylistSummary
import com.thelukez.lzmusic.ui.components.SheetRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PlaylistPickerViewModel @Inject constructor(
    private val repo: PlaylistRepository,
) : ViewModel() {
    /** User playlists by name, ignoring case. */
    val userPlaylists: StateFlow<List<PlaylistSummary>> = repo.userPlaylists
        .map { list -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.orEmpty() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun add(key: PlaylistKey, songIds: List<Long>): AddResult = repo.add(key, songIds)

    /** Creates the playlist and fills it; an invalid name adds nothing. */
    suspend fun createAndAdd(name: String, songIds: List<Long>): CreateResult {
        val result = repo.create(name)
        if (result is CreateResult.Created) repo.add(result.key, songIds)
        return result
    }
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnAdded by rememberUpdatedState(onAdded)
    var pending by remember { mutableStateOf<List<Long>?>(null) }

    pending?.let { songIds ->
        val viewModel: PlaylistPickerViewModel = hiltViewModel()
        // The sheet leaves composition at once, so the work and its toast run in this scope instead.
        PlaylistPickerSheet(
            userPlaylists = viewModel.userPlaylists.collectAsStateWithLifecycle().value,
            onPick = { key, name ->
                pending = null
                scope.launch {
                    val result = viewModel.add(key, songIds)
                    showAdded(context, name, result)
                    currentOnAdded()
                }
            },
            onCreate = { name ->
                pending = null
                scope.launch {
                    when (val result = viewModel.createAndAdd(name, songIds)) {
                        is CreateResult.Created -> {
                            val added = AddResult(added = songIds.distinct().size, alreadyThere = 0)
                            showAdded(context, name.trim(), added)
                            currentOnAdded()
                        }
                        // The dialog checks the name, so this only happens when another playlist took it meanwhile.
                        is CreateResult.Invalid -> Toast.makeText(
                            context,
                            playlistNameErrorText(context.resources, result.error),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
            onDismiss = { pending = null },
        )
    }
    return { songIds -> if (songIds.isNotEmpty()) pending = songIds }
}

private fun showAdded(context: Context, name: String, result: AddResult) {
    Toast.makeText(
        context,
        addedToPlaylistMessage(context.resources, name, result.added, result.alreadyThere),
        Toast.LENGTH_SHORT,
    ).show()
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
