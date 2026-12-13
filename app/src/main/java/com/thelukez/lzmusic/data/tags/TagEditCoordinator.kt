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
import com.thelukez.lzmusic.domain.tags.AudioTags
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
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TagBatchState {
    data object Idle : TagBatchState

    data class Running(val done: Int, val total: Int) : TagBatchState

    /** [succeeded] counts songs whose tags were written, including those whose rename failed. */
    data class Finished(val succeeded: Int, val problems: List<TagFileProblem>) : TagBatchState
}

data class TagFileProblem(val displayName: String, val message: String)

/**
 * Runs one tag edit over a list of songs in the app scope, so it survives leaving the editor. Per song, in
 * order: hold the player if the song is playing, write with [SafeTagWriter], update the Room row from the
 * written tags, bump the album's artwork version after a cover edit, ask MediaStore to rescan the file, and
 * refresh the player's queue (resuming a held song). A failed song becomes a [TagFileProblem] and the batch
 * goes on. Ends with a library sync, so album IDs and other MediaStore values catch up with the files.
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

    /** Starts editing [songs] with [edit]. Returns false, and does nothing, while a batch is running. */
    fun start(songs: List<Song>, edit: TagEdit): Boolean {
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
        library.requestSync()
    }

    /** Finishes write-backs a killed process left open; the ones that cannot be restored are reported. */
    private suspend fun recoverEarlierEdits(): List<TagFileProblem> {
        val results = try {
            withContext(io) { recovery.recover() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return listOf(TagFileProblem(RECOVERY_NAME, "recovering earlier edits failed: ${describe(e)}"))
        }
        return results.filterIsInstance<RecoveryResult.Failed>().map { failed ->
            val name = runCatching { songDao.getById(failed.songId)?.displayName }.getOrNull() ?: "song ${failed.songId}"
            TagFileProblem(name, "${failed.message}; backup kept at ${failed.backupKeptAt.path}")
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
        var updated: Song? = null
        val written = try {
            when (val result = withContext(io) { writer.write(TagTarget(song.id, song.displayName), edit) }) {
                is TagWriteResult.Success -> {
                    updated = store(song, edit, result.tags, result.displayName)
                    true
                }
                is TagWriteResult.RenameFailed -> {
                    // The tags are in the file, so the song counts as edited; it keeps its old name unless
                    // MediaStore reports the one it picked instead.
                    updated = store(song, edit, result.tags, result.actualName ?: song.displayName)
                    problems += TagFileProblem(song.displayName, result.message)
                    true
                }
                is TagWriteResult.Failed -> {
                    val kept = result.backupKeptAt?.let { "; backup kept at ${it.path}" }.orEmpty()
                    problems += TagFileProblem(song.displayName, result.message + kept)
                    false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problems += TagFileProblem(song.displayName, describe(e))
            false
        }
        if (updated != null || hold != null) {
            try {
                player.refreshSongs(listOfNotNull(updated), hold)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Refreshing the player after the tag edit of song ${song.id} failed", e)
            }
        }
        return written
    }

    /** Updates the Room row and MediaStore after a write. Returns the song as Room has it now. */
    private suspend fun store(song: Song, edit: TagEdit, tags: AudioTags, displayName: String): Song? {
        val row = songDao.getById(song.id) ?: return null
        songDao.update(row.withEdit(edit, tags, displayName))
        val updated = songDao.getById(song.id)?.toSong()
        if (edit.artwork != ArtworkChange.Keep) artworkVersions.bump(row.albumId)
        try {
            withContext(io) { files.absolutePath(song.id) }?.let(rescanner::rescan)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Room already has the new values and the sync after the batch reads the file again.
            Log.w(TAG, "Rescan after the tag edit of song ${song.id} failed", e)
        }
        return updated
    }

    private fun describe(e: Exception): String = e.message ?: e.javaClass.simpleName

    private companion object {
        const val TAG = "TagEditCoordinator"

        /** Shown in place of a file name when recovery as a whole failed. */
        const val RECOVERY_NAME = "Earlier edits"
    }
}
