package com.thelukez.lzmusic.data.tags

import android.util.Log
import com.thelukez.lzmusic.data.artwork.ArtworkVersions
import com.thelukez.lzmusic.data.db.SongDao
import com.thelukez.lzmusic.data.mediastore.MediaRescanner
import com.thelukez.lzmusic.data.repository.LibraryRepository
import com.thelukez.lzmusic.data.repository.toSong
import com.thelukez.lzmusic.di.ApplicationScope
import com.thelukez.lzmusic.di.IoDispatcher
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.tags.ArtworkChange
import com.thelukez.lzmusic.domain.tags.TagEdit
import com.thelukez.lzmusic.playback.EditHold
import com.thelukez.lzmusic.playback.PlayerConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TagBatchState {
    data object Idle : TagBatchState

    data class Running(val done: Int, val total: Int) : TagBatchState

    /** [succeeded] counts songs whose tags were written, including those whose rename failed. */
    data class Finished(val succeeded: Int, val problems: List<TagFileProblem>) : TagBatchState
}

data class TagFileProblem(val displayName: String, val message: String)

/** The most songs one edit may change (global constraint). */
const val MAX_SONGS_PER_EDIT = 500

/**
 * Runs one tag edit over a list of songs in the app scope, so it survives leaving the editor. Per song, in
 * order: hold the player if the song is playing, write with [SafeTagWriter], update the Room row from the
 * written tags, rescan the file and wait for MediaStore (at most [RESCAN_TIMEOUT_MS]), then bump the album's
 * artwork version after a cover edit and refresh the player's queue (resuming a held song). Bumping only after
 * the scan keeps the old MediaStore thumbnail from being cached under the new version. A failed song becomes a
 * [TagFileProblem] and the batch goes on. Ends with a library sync, so album IDs and other MediaStore values
 * catch up with the files.
 */
@Singleton
class TagEditCoordinator @Inject constructor(
    private val writer: SafeTagWriter,
    private val recovery: EditRecovery,
    private val songDao: SongDao,
    private val files: MediaFileAccess,
    private val rescanner: MediaRescanner,
    private val player: PlayerConnection,
    private val artworkVersions: ArtworkVersions,
    private val library: LibraryRepository,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val _state = MutableStateFlow<TagBatchState>(TagBatchState.Idle)
    val state: StateFlow<TagBatchState> = _state.asStateFlow()

    /**
     * Starts editing [songs] with [edit]. Returns false, and does nothing, while a batch is running or when
     * [songs] has more than [MAX_SONGS_PER_EDIT] entries.
     */
    fun start(songs: List<Song>, edit: TagEdit): Boolean {
        if (songs.size > MAX_SONGS_PER_EDIT) return false
        while (true) {
            val current = _state.value
            if (current is TagBatchState.Running) return false
            if (_state.compareAndSet(current, TagBatchState.Running(0, songs.size))) break
        }
        scope.launch { run(songs, edit) }
        return true
    }

    /** Clears the summary of a finished batch. */
    fun dismissSummary() {
        _state.update { if (it is TagBatchState.Finished) TagBatchState.Idle else it }
    }

    private suspend fun run(songs: List<Song>, edit: TagEdit) {
        val problems = mutableListOf<TagFileProblem>()
        var succeeded = 0
        try {
            problems += recoverEarlierEdits()
            songs.forEachIndexed { i, song ->
                if (editOne(song, edit, problems)) succeeded++
                _state.value = TagBatchState.Running(i + 1, songs.size)
            }
        } finally {
            _state.value = TagBatchState.Finished(succeeded, problems)
        }
        try {
            library.requestSync()
        } catch (e: Exception) {
            Log.w(TAG, "Library sync after the tag edit batch could not start", e)
        }
    }

    /** Finishes write-backs a killed process left open; the ones that cannot be restored are reported. */
    private suspend fun recoverEarlierEdits(): List<TagFileProblem> {
        val results = try {
            withContext(io) { recovery.recover() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Recovering earlier tag edits failed", e)
            return listOf(TagFileProblem(RECOVERY_NAME, "recovering earlier edits failed: ${describe(e)}"))
        }
        return results.filterIsInstance<RecoveryResult.Failed>().map { failed ->
            val name = try {
                songDao.getById(failed.songId)?.displayName
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            TagFileProblem(name ?: "song ${failed.songId}", "${failed.message}; backup kept at ${failed.backupKeptAt.path}")
        }
    }

    /** Returns true when the song's tags were written. */
    private suspend fun editOne(song: Song, edit: TagEdit, problems: MutableList<TagFileProblem>): Boolean {
        val hold: EditHold? = try {
            player.holdForEdit(song.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val result = try {
            withContext(io) { writer.write(TagTarget(song.id, song.displayName), edit) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TagWriteResult.Failed(TagWriteStep.Copy, describe(e), null, e)
        }
        var coverWritten = edit.artwork != ArtworkChange.Keep
        val (tags, displayName) = when (result) {
            is TagWriteResult.Success -> {
                if (result.coverSkipped) {
                    coverWritten = false
                    problems += TagFileProblem(song.displayName, COVER_SKIPPED)
                }
                result.tags to result.displayName
            }
            is TagWriteResult.RenameFailed -> {
                // The tags are in the file, so the song counts as edited; it keeps its old name unless
                // MediaStore reports the one it picked instead.
                Log.w(TAG, "Rename after the tag edit of song ${song.id} (${song.displayName}): ${result.message}", result.cause)
                problems += TagFileProblem(song.displayName, result.message)
                result.tags to (result.actualName ?: song.displayName)
            }
            is TagWriteResult.Failed -> {
                Log.w(TAG, "Tag edit of song ${song.id} (${song.displayName}) failed at ${result.step}: ${result.message}", result.cause)
                val kept = result.backupKeptAt?.let { "; backup kept at ${it.path}" }.orEmpty()
                problems += TagFileProblem(song.displayName, result.message + kept)
                refresh(song, emptyList(), hold)
                return false
            }
        }
        // From here on the file holds the edit: whatever fails below, the song counts as written.
        val updated = try {
            songDao.getById(song.id)?.let { row ->
                songDao.update(row.withEdit(edit, tags, displayName))
                songDao.getById(song.id)?.toSong()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problems += TagFileProblem(song.displayName, "library not updated: ${describe(e)}")
            null
        }
        awaitRescan(song.id)
        if (coverWritten) artworkVersions.bump((updated ?: song).albumId)
        refresh(song, listOfNotNull(updated), hold)
        return true
    }

    /** Rescans the song's file and waits for MediaStore; a timeout or error only delays the next step. */
    private suspend fun awaitRescan(songId: Long) {
        try {
            val path = withContext(io) { files.absolutePath(songId) } ?: return
            if (withTimeoutOrNull(RESCAN_TIMEOUT_MS) { rescanner.rescanAndWait(path) } == null) {
                Log.w(TAG, "Rescan after the tag edit of song $songId did not finish in $RESCAN_TIMEOUT_MS ms")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The sync after the batch reads the file again.
            Log.w(TAG, "Rescan after the tag edit of song $songId failed", e)
        }
    }

    private suspend fun refresh(song: Song, updated: List<Song>, hold: EditHold?) {
        if (updated.isEmpty() && hold == null) return
        try {
            player.refreshSongs(updated, hold)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Refreshing the player after the tag edit of song ${song.id} failed", e)
        }
    }

    private fun describe(e: Exception): String = e.message ?: e.javaClass.simpleName

    companion object {
        /** How long a song waits for its MediaStore rescan before the batch goes on. */
        const val RESCAN_TIMEOUT_MS = 5_000L

        private const val TAG = "TagEditCoordinator"

        /** The format of the song cannot store cover art, so the edit was written without the cover. */
        private const val COVER_SKIPPED = "cover art not saved: this format cannot store it"

        /** Shown in place of a file name when recovery as a whole failed. */
        private const val RECOVERY_NAME = "Earlier edits"
    }
}
