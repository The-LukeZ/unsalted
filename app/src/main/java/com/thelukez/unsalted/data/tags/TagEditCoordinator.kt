package com.thelukez.unsalted.data.tags

import android.os.SystemClock
import android.util.Log
import com.thelukez.unsalted.data.artwork.ArtworkVersions
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.data.mediastore.MediaRescanner
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.data.repository.toSong
import com.thelukez.unsalted.di.ApplicationScope
import com.thelukez.unsalted.di.IoDispatcher
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.playback.EditHold
import com.thelukez.unsalted.playback.PlayerConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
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
 * written tags, and resume a held song at once. After the last song: one MediaStore scan of every written file
 * (at most [rescanTimeoutMs] for the whole batch), then the artwork versions of cover edits are bumped and the
 * player's queue is refreshed. Bumping only after the scan keeps the old MediaStore thumbnail from being cached
 * under the new version. A failed song becomes a [TagFileProblem] and the batch goes on. Ends with a library
 * sync, so album IDs and other MediaStore values catch up with the files.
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
        val written = mutableListOf<WrittenSong>()
        val batchStart = SystemClock.elapsedRealtime()
        try {
            try {
                problems += recoverEarlierEdits()
                songs.forEachIndexed { i, song ->
                    editOne(song, edit, problems)?.let { written += it }
                    _state.value = TagBatchState.Running(i + 1, songs.size)
                }
            } finally {
                // Also after a cancellation or an Error: the songs already written still get their bump and queue
                // refresh. NonCancellable lets the rescan wait run in a cancelled scope (it has its own timeout);
                // the cancellation itself still propagates once this block ends.
                withContext(NonCancellable) { finishBatch(written) }
            }
        } finally {
            val succeeded = written.size
            Log.d(TIMING_TAG, "batch of ${songs.size}: $succeeded written in ${SystemClock.elapsedRealtime() - batchStart} ms")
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

    /** A song whose tags were written: [song] as Room has it afterwards, and whether its cover was written. */
    private class WrittenSong(val song: Song, val updated: Boolean, val coverWritten: Boolean, val path: String?)

    /** Returns the written song, or null when its tags were not written. */
    private suspend fun editOne(song: Song, edit: TagEdit, problems: MutableList<TagFileProblem>): WrittenSong? {
        val start = SystemClock.elapsedRealtime()
        val hold: EditHold? = try {
            player.holdForEdit(song.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val held = SystemClock.elapsedRealtime()
        val result = try {
            withContext(io) { writer.write(TagTarget(song.id, song.displayName), edit) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TagWriteResult.Failed(TagWriteStep.Copy, describe(e), null, e)
        }
        val wrote = SystemClock.elapsedRealtime()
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
                logTiming(song, start, held, wrote, null)
                return null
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
        val stored = SystemClock.elapsedRealtime()
        // A held song resumes now, not after the batch; the queue catches up with every song after the rescan.
        if (hold != null) refresh(song, listOfNotNull(updated), hold)
        val path = pathOf(song.id)
        logTiming(song, start, held, wrote, stored)
        return WrittenSong(updated ?: song, updated != null, coverWritten, path)
    }

    private fun logTiming(song: Song, start: Long, held: Long, wrote: Long, stored: Long?) {
        val end = SystemClock.elapsedRealtime()
        val room = stored?.let { "room ${it - wrote} ms, " }.orEmpty()
        Log.d(TIMING_TAG, "song ${song.id}: hold ${held - start} ms, write ${wrote - held} ms, ${room}total ${end - start} ms")
    }

    /** The song's file path after the write (and rename), or null when it cannot be read; the sync catches up. */
    private suspend fun pathOf(songId: Long): String? =
        try {
            withContext(io) { files.absolutePath(songId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Path of song $songId for the rescan could not be read", e)
            null
        }

    /**
     * After the last write: one MediaStore scan of every written file, then the cover bumps and the queue refresh.
     * A timeout or error only delays the bumps; the sync after the batch reads the files again.
     */
    private suspend fun finishBatch(written: List<WrittenSong>) {
        if (written.isEmpty()) return
        val start = SystemClock.elapsedRealtime()
        val paths = written.mapNotNull { it.path }
        try {
            val timeoutMs = rescanTimeoutMs(paths.size)
            if (withTimeoutOrNull(timeoutMs) { rescanner.rescanAndWait(paths) } == null) {
                Log.w(TAG, "Rescan after the tag edit of ${paths.size} songs did not finish in $timeoutMs ms")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Rescan after the tag edit of ${paths.size} songs failed", e)
        }
        val scanned = SystemClock.elapsedRealtime()
        val covers = written.filter { it.coverWritten }.map { it.song }
        if (covers.isNotEmpty()) artworkVersions.coversEdited(covers.map { it.id }, covers.map { it.albumId })
        val updated = written.filter { it.updated }.map { it.song }
        if (updated.isNotEmpty()) {
            try {
                player.refreshSongs(updated, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Refreshing the player after the tag edit batch failed", e)
            }
        }
        Log.d(TIMING_TAG, "batch rescan of ${paths.size} files ${scanned - start} ms, refresh ${SystemClock.elapsedRealtime() - scanned} ms")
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
        /** How long a batch of one song waits for its MediaStore rescan before the cover bumps go ahead anyway. */
        const val RESCAN_TIMEOUT_MS = 5_000L

        /** The longest a batch waits for its rescan, however many songs it has. */
        const val MAX_RESCAN_TIMEOUT_MS = 30_000L

        /** Extra wait per file after the first: MediaProvider scans the files of one request one by one. */
        private const val RESCAN_TIMEOUT_PER_EXTRA_FILE_MS = 250L

        /** The one timeout of a batch's rescan of [count] files. */
        fun rescanTimeoutMs(count: Int): Long =
            (RESCAN_TIMEOUT_MS + RESCAN_TIMEOUT_PER_EXTRA_FILE_MS * (count - 1).coerceAtLeast(0)).coerceAtMost(MAX_RESCAN_TIMEOUT_MS)

        private const val TAG = "TagEditCoordinator"

        /** Per-step timings of the save path, for finding where the time goes on a phone. */
        private const val TIMING_TAG = SafeTagWriter.TIMING_TAG

        /** The format of the song cannot store cover art, so the edit was written without the cover. */
        private const val COVER_SKIPPED = "cover art not saved: this format cannot store it"

        /** Shown in place of a file name when recovery as a whole failed. */
        private const val RECOVERY_NAME = "Earlier edits"
    }
}
