package com.thelukez.unsalted.ui.tags

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.data.tags.CoverArtEncoder
import com.thelukez.unsalted.data.tags.MAX_SONGS_PER_EDIT
import com.thelukez.unsalted.data.tags.MediaFileAccess
import com.thelukez.unsalted.data.tags.TagBatchState
import com.thelukez.unsalted.data.tags.TagEditCoordinator
import com.thelukez.unsalted.data.tags.TagEngine
import com.thelukez.unsalted.di.IoDispatcher
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.AudioTags
import com.thelukez.unsalted.domain.tags.FieldChange
import com.thelukez.unsalted.domain.tags.FieldDraft
import com.thelukez.unsalted.domain.tags.FileNameError
import com.thelukez.unsalted.domain.tags.NumberError
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.domain.tags.draftFor
import com.thelukez.unsalted.domain.tags.toChange
import com.thelukez.unsalted.domain.tags.validateFileBaseName
import com.thelukez.unsalted.domain.tags.validateNumber
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface TagEditorState {
    /** Reading the tags of the selected songs: [read] of [total] done. */
    data class Loading(val read: Int, val total: Int) : TagEditorState

    /**
     * Nothing to edit, so the editor closes: the selection is gone (lost draft after process death, or none of
     * the songs is in the library), or it has more than [MAX_SONGS_PER_EDIT] songs (with
     * [TagEditorMessage.TooManySongs]).
     */
    data object Missing : TagEditorState

    /**
     * [songCount] counts the songs the edit applies to (supported and readable); [unsupportedCount] the selected
     * songs it skips. [fileBaseName] and [fileExtension] are set only when exactly one song is edited.
     * [previewSongId] is the first song, whose own cover the preview shows for [ArtworkChange.Keep].
     * [coverUnsupportedCount] counts the edited songs whose format cannot store cover art (WAV without an ID3
     * chunk, for example): a cover change skips them, and the summary lists them.
     */
    data class Ready(
        val fields: Map<TagField, FieldDraft>,
        val fileBaseName: String?,
        val fileExtension: String?,
        val fileNameError: FileNameError?,
        val numberErrors: Map<TagField, NumberError>,
        val cover: ArtworkChange,
        val hasExistingCover: Boolean,
        val unsupportedCount: Int,
        val songCount: Int,
        val previewSongId: Long,
        val coverUnsupportedCount: Int = 0,
    ) : TagEditorState {
        /** A cover change is offered while at least one edited song can store it. */
        val canEditCover: Boolean
            get() = coverUnsupportedCount < songCount
    }
}

/** What the system write request ([MediaStore.createWriteRequest]) is for: [uris] of the songs [edit] applies to. */
data class SaveRequest(val uris: List<Uri>, val edit: TagEdit)

/**
 * Asked before an edit that cannot be undone touches more than one song: a cover removal or replacement
 * ([cover], null when the cover is kept) or cleared fields.
 */
data class SaveConfirmation(val songCount: Int, val cover: ArtworkChange?, val clearedFields: List<TagField>)

enum class TagEditorMessage { BatchRunning, TooManySongs, ImageUnreadable, NothingEditable }

@HiltViewModel(assistedFactory = TagEditorViewModel.Factory::class)
class TagEditorViewModel @AssistedInject constructor(
    @Assisted draftKey: Long,
    drafts: TagEditDrafts,
    private val library: LibraryRepository,
    private val engine: TagEngine,
    private val files: MediaFileAccess,
    private val coverEncoder: CoverArtEncoder,
    private val songDao: SongDao,
    private val coordinator: TagEditCoordinator,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val _state = MutableStateFlow<TagEditorState>(TagEditorState.Loading(0, 0))
    val state: StateFlow<TagEditorState> = _state.asStateFlow()

    private val _confirmation = MutableStateFlow<SaveConfirmation?>(null)
    val confirmation: StateFlow<SaveConfirmation?> = _confirmation.asStateFlow()

    private val _message = MutableStateFlow<TagEditorMessage?>(null)
    val message: StateFlow<TagEditorMessage?> = _message.asStateFlow()

    /** Save stays disabled while a batch runs. */
    val isBatchRunning: StateFlow<Boolean> = coordinator.state
        .map { it is TagBatchState.Running }
        .stateIn(viewModelScope, SharingStarted.Eagerly, coordinator.state.value is TagBatchState.Running)

    private val closedEvents = Channel<Unit>(Channel.CONFLATED)

    /** Fires when the editor should close: the edit was handed to the batch, or there was nothing to save. */
    val closed: Flow<Unit> = closedEvents.receiveAsFlow()

    /** The songs the edit applies to, in selection order. */
    private var editable: List<Song> = emptyList()

    /** Names of the other files in the single song's folder, for the duplicate check. */
    private var otherNamesInFolder: List<String> = emptyList()
    private var originalBaseName: String? = null

    /** The edit waiting for the system write dialog's answer. */
    private var pending: TagEdit? = null

    init {
        val ids = drafts.get(draftKey)
        if (ids == null) {
            _state.value = TagEditorState.Missing
        } else {
            viewModelScope.launch { load(ids) }
        }
    }

    private suspend fun load(ids: List<Long>) {
        val byId = library.songsByIds(ids).associateBy { it.id }
        val songs = ids.distinct().mapNotNull { byId[it] }
        if (songs.isEmpty()) {
            _state.value = TagEditorState.Missing
            return
        }
        // Refused before any file is read, so the write request can never cover more than the limit.
        if (songs.size > MAX_SONGS_PER_EDIT) {
            _message.value = TagEditorMessage.TooManySongs
            _state.value = TagEditorState.Missing
            return
        }
        _state.value = TagEditorState.Loading(0, songs.size)
        val readable = mutableListOf<Pair<Song, AudioTags>>()
        var hasCover = false
        var coverUnsupported = 0
        withContext(io) {
            songs.forEachIndexed { i, song ->
                val file = files.absolutePathOrNull(song.id)?.let(::File)
                if (file != null && engine.supports(file)) {
                    val tags = try {
                        engine.read(file)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Cannot read the tags of song ${song.id}; it is skipped", e)
                        null
                    }
                    if (tags != null) {
                        readable += song to tags
                        if (!hasCover) hasCover = hasPictures(file)
                        if (!supportsCover(file)) coverUnsupported++
                    }
                }
                _state.value = TagEditorState.Loading(i + 1, songs.size)
            }
        }
        editable = readable.map { it.first }
        val tagsOfEach = readable.map { it.second }
        val single = editable.singleOrNull()?.takeIf { songs.size == 1 }
        if (single != null) {
            otherNamesInFolder = songDao.displayNamesIn(single.relativePath).toMutableList().apply { remove(single.displayName) }
            originalBaseName = single.displayName.substringBeforeLast('.')
        }
        _state.value = TagEditorState.Ready(
            fields = TagField.entries.associateWith { draftFor(it, tagsOfEach) },
            fileBaseName = originalBaseName,
            fileExtension = single?.displayName?.substringAfterLast('.', ""),
            fileNameError = null,
            numberErrors = emptyMap(),
            cover = ArtworkChange.Keep,
            hasExistingCover = hasCover,
            unsupportedCount = songs.size - editable.size,
            songCount = editable.size,
            previewSongId = songs.first().id,
            coverUnsupportedCount = coverUnsupported,
        )
    }

    /** Whether [file] embeds any picture; an unreadable file counts as none. */
    private fun hasPictures(file: File): Boolean = try {
        engine.snapshot(file).pictures.isNotEmpty()
    } catch (e: Exception) {
        Log.w(TAG, "Cannot check the pictures of ${file.name}", e)
        false
    }

    /** Whether [file] can store cover art; an unreadable file counts as not. */
    private fun supportsCover(file: File): Boolean = try {
        engine.supportsCover(file)
    } catch (e: Exception) {
        Log.w(TAG, "Cannot check whether ${file.name} can store cover art", e)
        false
    }

    private fun MediaFileAccess.absolutePathOrNull(songId: Long): String? = try {
        absolutePath(songId)
    } catch (e: Exception) {
        Log.w(TAG, "No path for song $songId", e)
        null
    }

    private inline fun updateReady(transform: (TagEditorState.Ready) -> TagEditorState.Ready) {
        _state.update { if (it is TagEditorState.Ready) transform(it) else it }
    }

    fun onFieldChange(field: TagField, text: String) = updateReady { ready ->
        val draft = ready.fields.getValue(field).copy(text = text, touched = true)
        val error = validateNumber(field, text)
        ready.copy(
            fields = ready.fields + (field to draft),
            numberErrors = if (error == null) ready.numberErrors - field else ready.numberErrors + (field to error),
        )
    }

    fun onFileNameChange(text: String) = updateReady { ready ->
        if (ready.fileBaseName == null) return@updateReady ready
        ready.copy(fileBaseName = text, fileNameError = fileNameError(text, ready.fileExtension.orEmpty()))
    }

    private fun fileNameError(text: String, extension: String): FileNameError? =
        validateFileBaseName(text.trim(), otherNamesInFolder, extension)

    /** Re-encodes the picked image as the new cover; an unreadable image leaves the cover as it was. */
    fun onCoverPicked(uri: Uri) {
        viewModelScope.launch {
            val jpeg = try {
                withContext(io) { coverEncoder.encode(uri) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cannot use the picked image", e)
                _message.value = TagEditorMessage.ImageUnreadable
                return@launch
            }
            updateReady { if (it.canEditCover) it.copy(cover = ArtworkChange.Replace(jpeg)) else it }
        }
    }

    /** Removes the songs' cover art; with no existing cover it only drops a picked image (back to Keep). */
    fun onRemoveCover() = updateReady {
        if (!it.canEditCover) return@updateReady it
        it.copy(cover = if (it.hasExistingCover) ArtworkChange.Remove else ArtworkChange.Keep)
    }

    fun messageShown() {
        _message.value = null
    }

    /**
     * The write request for the current edit, or null when there is none to make: invalid input (errors are
     * shown), an empty edit (the editor closes), a running batch (a message is shown), or a
     * cover change or cleared field on several songs, which waits for [confirmSave].
     */
    fun saveRequest(): SaveRequest? {
        val ready = _state.value as? TagEditorState.Ready ?: return null
        val numberErrors = ready.fields
            .filter { (_, draft) -> draft.touched }
            .mapNotNull { (field, draft) -> validateNumber(field, draft.text)?.let { field to it } }
            .toMap()
        val nameError = ready.fileBaseName
            ?.takeIf { it.trim() != originalBaseName }
            ?.let { fileNameError(it, ready.fileExtension.orEmpty()) }
        if (numberErrors.isNotEmpty() || nameError != null) {
            _state.value = ready.copy(numberErrors = numberErrors, fileNameError = nameError)
            return null
        }
        if (editable.isEmpty()) {
            _message.value = TagEditorMessage.NothingEditable
            return null
        }
        val edit = TagEdit(
            fields = ready.fields.mapValues { (_, draft) -> draft.toChange() },
            artwork = ready.cover,
            fileBaseName = ready.fileBaseName?.trim()?.takeIf { it != originalBaseName },
        )
        if (edit.isEmpty) {
            closedEvents.trySend(Unit)
            return null
        }
        if (isBatchRunning.value) {
            _message.value = TagEditorMessage.BatchRunning
            return null
        }
        val cleared = edit.fields.filterValues { it == FieldChange.Clear }.keys.toList()
        if (editable.size > 1 && (edit.artwork != ArtworkChange.Keep || cleared.isNotEmpty())) {
            pending = edit
            _confirmation.value = SaveConfirmation(
                songCount = editable.size,
                cover = edit.artwork.takeIf { it != ArtworkChange.Keep },
                clearedFields = cleared,
            )
            return null
        }
        return request(edit)
    }

    /** The write request for the edit the confirmation asked about. */
    fun confirmSave(): SaveRequest? {
        _confirmation.value ?: return null
        _confirmation.value = null
        return pending?.let(::request)
    }

    fun dismissConfirmation() {
        _confirmation.value = null
        pending = null
    }

    private fun request(edit: TagEdit): SaveRequest {
        pending = edit
        val uris = editable.map { ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.id) }
        return SaveRequest(uris, edit)
    }

    /** The answer of the system write dialog: granted starts the batch and closes the editor; denied does nothing. */
    fun onWriteResult(granted: Boolean) {
        val edit = pending ?: return
        pending = null
        if (!granted) return
        // Over 500 songs never reaches the write request, so false here means another batch is running.
        if (coordinator.start(editable, edit)) {
            closedEvents.trySend(Unit)
        } else {
            _message.value = TagEditorMessage.BatchRunning
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(draftKey: Long): TagEditorViewModel
    }

    private companion object {
        const val TAG = "TagEditorViewModel"
    }
}
