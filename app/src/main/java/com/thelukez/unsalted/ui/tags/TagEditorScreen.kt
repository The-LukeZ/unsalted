package com.thelukez.unsalted.ui.tags

import android.app.Activity
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.thelukez.unsalted.R
import com.thelukez.unsalted.data.tags.MAX_SONGS_PER_EDIT
import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.FileNameError
import com.thelukez.unsalted.domain.tags.NumberError
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.ui.components.SongArtworkImage
import com.thelukez.unsalted.ui.detail.DetailTopBar

/** Edits the tags of the songs stored under [draftKey] in [TagEditDrafts]. */
@Composable
fun TagEditorScreen(
    draftKey: Long,
    onBack: () -> Unit,
    viewModel: TagEditorViewModel = hiltViewModel<TagEditorViewModel, TagEditorViewModel.Factory> { it.create(draftKey) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val running by viewModel.isBatchRunning.collectAsStateWithLifecycle()
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) { viewModel.closed.collect { onBack() } }
    LaunchedEffect(state) { if (state == TagEditorState.Missing) onBack() }
    LaunchedEffect(message) {
        val text = when (message ?: return@LaunchedEffect) {
            TagEditorMessage.BatchRunning -> context.getString(R.string.tag_batch_running)
            TagEditorMessage.TooManySongs -> context.resources.getQuantityString(R.plurals.tag_too_many_songs, MAX_SONGS_PER_EDIT, MAX_SONGS_PER_EDIT)
            TagEditorMessage.ImageUnreadable -> context.getString(R.string.tag_image_unreadable)
            TagEditorMessage.NothingEditable -> context.getString(R.string.tag_nothing_editable)
        }
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.messageShown()
    }

    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onWriteResult(granted = it.resultCode == Activity.RESULT_OK)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::onCoverPicked)
    }
    val launchRequest: (SaveRequest?) -> Unit = { request ->
        if (request != null) {
            val sender = MediaStore.createWriteRequest(context.contentResolver, request.uris).intentSender
            writeLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    val ready = state as? TagEditorState.Ready
    Scaffold(
        topBar = {
            DetailTopBar(title = stringResource(R.string.edit_tags), onBack = onBack) {
                TextButton(
                    onClick = { launchRequest(viewModel.saveRequest()) },
                    enabled = ready != null && ready.songCount > 0 && !running,
                ) { Text(stringResource(R.string.tag_save)) }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when (val current = state) {
                is TagEditorState.Loading -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator()
                    if (current.total > 0) Text(stringResource(R.string.tag_reading, current.read, current.total))
                }
                TagEditorState.Missing -> Unit
                is TagEditorState.Ready -> EditorFields(
                    state = current,
                    onFieldChange = viewModel::onFieldChange,
                    onFileNameChange = viewModel::onFileNameChange,
                    onChooseImage = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onRemoveCover = viewModel::onRemoveCover,
                )
            }
        }
    }

    confirmation?.let { asked ->
        AlertDialog(
            onDismissRequest = viewModel::dismissConfirmation,
            text = { Text(confirmationText(asked)) },
            confirmButton = {
                TextButton(onClick = { launchRequest(viewModel.confirmSave()) }) {
                    Text(stringResource(R.string.tag_confirm_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissConfirmation) { Text(stringResource(R.string.tag_cancel)) }
            },
        )
    }
}

@Composable
private fun confirmationText(asked: SaveConfirmation): String {
    val lines = buildList {
        when (asked.cover) {
            ArtworkChange.Remove ->
                add(pluralStringResource(R.plurals.tag_confirm_remove_cover, asked.songCount, asked.songCount))
            is ArtworkChange.Replace ->
                add(pluralStringResource(R.plurals.tag_confirm_replace_cover, asked.songCount, asked.songCount))
            else -> Unit
        }
        if (asked.clearedFields.isNotEmpty()) {
            val names = asked.clearedFields.map { stringResource(it.labelRes) }.joinToString(", ")
            add(pluralStringResource(R.plurals.tag_confirm_clear, asked.songCount, names, asked.songCount))
        }
        add(stringResource(R.string.tag_confirm_no_undo))
    }
    return lines.joinToString(" ")
}

@Composable
private fun EditorFields(
    state: TagEditorState.Ready,
    onFieldChange: (TagField, String) -> Unit,
    onFileNameChange: (String) -> Unit,
    onChooseImage: () -> Unit,
    onRemoveCover: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CoverRow(state, onChooseImage, onRemoveCover)
        if (state.coverUnsupportedCount > 0) {
            Text(
                text = if (state.canEditCover) {
                    pluralStringResource(R.plurals.tag_cover_unsupported_some, state.coverUnsupportedCount, state.coverUnsupportedCount)
                } else {
                    stringResource(R.string.tag_cover_unsupported_all)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.unsupportedCount > 0) {
            Text(
                text = pluralStringResource(R.plurals.tag_unsupported, state.unsupportedCount, state.unsupportedCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.fileBaseName != null) {
            OutlinedTextField(
                value = state.fileBaseName,
                onValueChange = onFileNameChange,
                label = { Text(stringResource(R.string.tag_file_name)) },
                suffix = state.fileExtension?.takeIf { it.isNotEmpty() }?.let { { Text(".$it") } },
                isError = state.fileNameError != null,
                supportingText = state.fileNameError?.let { { Text(stringResource(it.messageRes)) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        for ((field, draft) in state.fields) {
            val error = state.numberErrors[field]
            OutlinedTextField(
                value = draft.text,
                onValueChange = { onFieldChange(field, it) },
                label = { Text(stringResource(field.labelRes)) },
                placeholder = if (draft.multipleValues) {
                    { Text(stringResource(R.string.tag_multiple_values)) }
                } else {
                    null
                },
                isError = error != null,
                supportingText = error?.let { { Text(numberErrorText(field, it)) } },
                keyboardOptions = if (field.isNumber) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CoverRow(state: TagEditorState.Ready, onChooseImage: () -> Unit, onRemoveCover: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val previewModifier = Modifier.size(120.dp).clip(RoundedCornerShape(8.dp))
        val description = stringResource(R.string.tag_cover_art)
        when (val cover = state.cover) {
            ArtworkChange.Keep -> SongArtworkImage(state.previewSongId, description, previewModifier)
            is ArtworkChange.Replace -> AsyncImage(
                model = cover.jpeg,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = previewModifier,
            )
            ArtworkChange.Remove -> Box(
                modifier = previewModifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_music_note),
                    contentDescription = stringResource(R.string.tag_cover_removed),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onChooseImage, enabled = state.canEditCover) {
                Text(stringResource(R.string.tag_cover_choose))
            }
            OutlinedButton(
                onClick = onRemoveCover,
                enabled = state.canEditCover &&
                    (state.cover is ArtworkChange.Replace || (state.cover == ArtworkChange.Keep && state.hasExistingCover)),
            ) { Text(stringResource(R.string.tag_cover_remove)) }
        }
    }
}

private val TagField.isNumber: Boolean
    get() = this == TagField.Track || this == TagField.Disc || this == TagField.Year

private val TagField.labelRes: Int
    get() = when (this) {
        TagField.Title -> R.string.tag_field_title
        TagField.Artist -> R.string.tag_field_artist
        TagField.Album -> R.string.tag_field_album
        TagField.AlbumArtist -> R.string.tag_field_album_artist
        TagField.Track -> R.string.tag_field_track
        TagField.Disc -> R.string.tag_field_disc
        TagField.Year -> R.string.tag_field_year
        TagField.Genre -> R.string.tag_field_genre
    }

private val FileNameError.messageRes: Int
    get() = when (this) {
        FileNameError.Blank -> R.string.tag_name_blank
        FileNameError.InvalidCharacter -> R.string.tag_name_invalid
        FileNameError.Reserved -> R.string.tag_name_reserved
        FileNameError.TooLong -> R.string.tag_name_too_long
        FileNameError.Exists -> R.string.tag_name_exists
    }

@Composable
private fun numberErrorText(field: TagField, error: NumberError): String = when (error) {
    NumberError.NotANumber -> stringResource(R.string.tag_number_not_a_number)
    NumberError.OutOfRange -> stringResource(R.string.tag_number_out_of_range, if (field == TagField.Year) 9999 else 999)
}
