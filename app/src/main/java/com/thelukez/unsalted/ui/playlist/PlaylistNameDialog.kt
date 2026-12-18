package com.thelukez.unsalted.ui.playlist

import android.content.res.Resources
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.NameCheck
import com.thelukez.unsalted.domain.PLAYLIST_NAME_MAX
import com.thelukez.unsalted.domain.PlaylistNameError
import com.thelukez.unsalted.domain.checkPlaylistName

/** Text for a rejected playlist name. */
fun playlistNameErrorText(resources: Resources, error: PlaylistNameError): String = when (error) {
    PlaylistNameError.Blank -> resources.getString(R.string.playlist_error_blank)
    PlaylistNameError.TooLong -> resources.getString(R.string.playlist_error_too_long, PLAYLIST_NAME_MAX)
    PlaylistNameError.Duplicate -> resources.getString(R.string.playlist_error_duplicate)
}

/**
 * Asks for a playlist name. The name is checked while typing with [checkPlaylistName] against [existingNames]
 * (playlist id to name; [exceptId] is the playlist being renamed): the error shows under the field and the
 * confirm button stays off while the name is invalid. [onConfirm] gets the trimmed name.
 */
@Composable
fun PlaylistNameDialog(
    title: String,
    initial: String,
    existingNames: Map<Long, String>,
    exceptId: Long?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val check = checkPlaylistName(text, existingNames, exceptId)
    val valid = check as? NameCheck.Ok
    // An empty field is not an error to show before the user typed anything.
    val error = (check as? NameCheck.Invalid)?.error
        ?.takeIf { it != PlaylistNameError.Blank || text != initial }
    val resources = LocalResources.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.playlist_name_field)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(playlistNameErrorText(resources, it)) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { valid?.let { onConfirm(it.name) } }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { valid?.let { onConfirm(it.name) } }, enabled = valid != null) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
