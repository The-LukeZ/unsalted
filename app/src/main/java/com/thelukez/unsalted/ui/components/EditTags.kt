package com.thelukez.unsalted.ui.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.thelukez.unsalted.R
import com.thelukez.unsalted.data.tags.MAX_SONGS_PER_EDIT
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.ui.tags.TagEditDrafts
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Gives [ProvideEditTags] the drafts holder, which Hilt creates once for the whole app. */
@HiltViewModel
class EditTagsViewModel @Inject constructor(
    val drafts: TagEditDrafts,
) : ViewModel()

/**
 * Opens the tag editor for the songs with these IDs. Provided once by [ProvideEditTags] at the app root, so every
 * song options sheet, the Now Playing sheet and every selection action bar can offer "Edit tags" without each
 * screen wiring navigation. Null (the default, for example in previews and tests that do not provide it) hides the
 * rows.
 */
val LocalEditTags = staticCompositionLocalOf<((List<Long>) -> Unit)?> { null }

/**
 * Provides [LocalEditTags]. More than [MAX_SONGS_PER_EDIT] IDs show a toast and open nothing; otherwise the IDs are
 * stored as a draft and [openEditor] gets the draft's key.
 */
@Composable
fun ProvideEditTags(
    openEditor: (draftKey: Long) -> Unit,
    viewModel: EditTagsViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val currentOpenEditor = rememberUpdatedState(openEditor)
    val editTags = remember(viewModel, context) {
        { songIds: List<Long> ->
            if (songIds.size > MAX_SONGS_PER_EDIT) {
                Toast.makeText(
                    context,
                    context.resources.getQuantityString(
                        R.plurals.tag_too_many_songs,
                        MAX_SONGS_PER_EDIT,
                        MAX_SONGS_PER_EDIT,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                currentOpenEditor.value(viewModel.drafts.put(songIds))
            }
        }
    }
    CompositionLocalProvider(LocalEditTags provides editTags, content = content)
}

/** [LocalEditTags] for a list of songs (the selection action bar), or null where no editor is provided. */
@Composable
fun rememberEditTagsOfSongs(): ((List<Song>) -> Unit)? {
    val editTags = LocalEditTags.current ?: return null
    return remember(editTags) { { songs: List<Song> -> editTags(songs.map { it.id }) } }
}
