package com.thelukez.unsalted.data.tags

import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.AudioTags
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.VerifyProblem
import com.thelukez.unsalted.domain.tags.verifyEdit
import java.io.File
import java.io.IOException
import kotlin.math.abs

data class TagTarget(val songId: Long, val displayName: String)

enum class TagWriteStep { Copy, Edit, VerifyTags, VerifyAudio, WriteBack, VerifyWritten, Restore }

sealed interface TagWriteResult {
    /**
     * The tags were written and verified; [displayName] is the song's name afterwards. [coverSkipped] is set when
     * the edit changed the cover but the file's format cannot store one: the rest of the edit was written.
     */
    data class Success(val tags: AudioTags, val displayName: String, val coverSkipped: Boolean = false) : TagWriteResult

    /**
     * The tags were written and verified, but the file did not get the requested name. [actualName] is the
     * name MediaStore reports when it adjusted the requested one; null when the rename threw.
     */
    data class RenameFailed(
        val tags: AudioTags,
        val message: String,
        val actualName: String?,
        val cause: Throwable? = null,
    ) : TagWriteResult

    /**
     * Nothing changed, or the original was restored, unless [backupKeptAt] is set: then restoring failed,
     * the original may be damaged and [backupKeptAt] holds its bytes from before the write. [cause] is the exception
     * behind the failure, when there was one, for the log.
     */
    data class Failed(
        val step: TagWriteStep,
        val message: String,
        val backupKeptAt: File?,
        val cause: Throwable? = null,
    ) : TagWriteResult
}

/**
 * The only path that writes tags to an original file. Edits a copy, verifies it, writes it back, verifies
 * the written bytes, and restores the backup when that fails. Every temp file keeps the original's
 * extension because [TagEngine] picks its reader by extension. Blocking; call on an IO thread.
 * [hashFile] hashes a local file (tests count the passes); [timingLog], when set, gets one line per write with
 * the time of each step.
 */
class SafeTagWriter(
    private val engine: TagEngine,
    private val files: MediaFileAccess,
    private val probe: AudioProbe,
    private val journal: EditJournal,
    private val workDir: File,
    private val backupDir: File,
    private val durationToleranceMs: Long = 250,
    private val hashFile: (File) -> String = ::sha256,
    private val timingLog: ((String) -> Unit)? = null,
) {
    private class StepFailure(val step: TagWriteStep, message: String, cause: Throwable? = null) : Exception(message, cause)

    fun write(target: TagTarget, edit: TagEdit): TagWriteResult = synchronized(journal) {
        val timer = StepTimer()
        val result = write(target, edit, timer)
        timingLog?.invoke("song ${target.songId}: ${timer.summary()}, ${result.javaClass.simpleName}")
        result
    }

    private fun write(target: TagTarget, edit: TagEdit, timer: StepTimer): TagWriteResult {
        val id = target.songId
        val extension = target.displayName.substringAfterLast('.', "")
        val suffix = if (extension.isEmpty()) "" else ".$extension"
        val backup = File(backupDir, "$id-backup$suffix")
        val editCopy = File(workDir, "$id-edit$suffix")

        // A kept backup may be the only good copy of a damaged original: never overwrite it.
        journal.pending().firstOrNull { it.songId == id }?.let { entry ->
            return TagWriteResult.Failed(TagWriteStep.Copy, "an earlier backup of song $id is still kept", entry.backup)
        }

        // A cover-only edit on a format without covers has nothing to write: skip it before any backup is made.
        skippedWithoutCopy(id, edit)?.let { return TagWriteResult.Success(it, target.displayName, coverSkipped = true) }

        val (tags, coverSkipped, nothingToWrite, backupSha) = try {
            prepare(id, backup, editCopy, edit, timer)
        } catch (e: StepFailure) {
            deleteQuietly(backup, editCopy)
            return TagWriteResult.Failed(e.step, e.message.orEmpty(), null, e.cause)
        }
        if (nothingToWrite) {
            deleteQuietly(backup, editCopy)
            return TagWriteResult.Success(tags, target.displayName, coverSkipped)
        }

        val stored = storeEdit(id, backup, editCopy, backupSha, timer)
        if (stored != null) return stored

        if (edit.fileBaseName == null) return TagWriteResult.Success(tags, target.displayName, coverSkipped)
        val baseName = target.displayName.substringBeforeLast('.')
        if (edit.fileBaseName == baseName) return TagWriteResult.Success(tags, target.displayName, coverSkipped)
        val requested = edit.fileBaseName + suffix
        return try {
            val actual = files.rename(id, requested)
            timer.mark("rename")
            if (actual == requested) {
                TagWriteResult.Success(tags, actual, coverSkipped)
            } else {
                TagWriteResult.RenameFailed(tags, "renamed to \"$actual\" instead of \"$requested\"", actual)
            }
        } catch (e: Exception) {
            TagWriteResult.RenameFailed(tags, "rename to \"$requested\" failed: ${describe(e)}", null, e)
        }
    }

    /**
     * The song's current tags when [edit] only changes the cover and the song's format cannot store one, read
     * from the original in place so that no copy is made; null when the edit is anything else, or when the
     * original cannot be read in place ([prepare] then decides on the backup).
     */
    private fun skippedWithoutCopy(id: Long, edit: TagEdit): AudioTags? {
        if (edit.artwork == ArtworkChange.Keep || edit.changedFields.isNotEmpty() || edit.fileBaseName != null) return null
        return try {
            val original = files.absolutePath(id)?.let(::File) ?: return null
            if (engine.supports(original) && !engine.supportsCover(original)) engine.read(original) else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * What [prepare] found: the edited [tags], whether a cover change was left out, whether no change is left to
     * write, and the SHA-256 of the backup (checked against the original).
     */
    private data class Prepared(
        val tags: AudioTags,
        val coverSkipped: Boolean,
        val nothingToWrite: Boolean,
        val backupSha: String,
    )

    /**
     * Steps 1 to 4: backup, edit copy, verify tags and audio. Returns the edited tags, and whether a cover change
     * was left out because the format cannot store a cover.
     */
    private fun prepare(id: Long, backup: File, editCopy: File, requested: TagEdit, timer: StepTimer): Prepared {
        val backupSha = step(TagWriteStep.Copy) {
            mkdirs(backupDir)
            mkdirs(workDir)
            // One read of the original makes both the synced backup and the edit copy.
            files.copyTo(id, backup, editCopy)
            timer.mark("copy")
            // Every later check is relative to the backup, so it must equal the original byte for byte. Its hash
            // also goes into the journal.
            val backupSha = hashFile(backup)
            if (files.sha256Of(id) != backupSha) {
                throw StepFailure(TagWriteStep.Copy, "backup does not match the original")
            }
            timer.mark("check backup")
            backupSha
        }

        // A cover the format cannot store is left out; the rest of the edit still applies.
        val coverSkipped = step(TagWriteStep.Edit) {
            if (!engine.supports(editCopy)) throw StepFailure(TagWriteStep.Edit, "format not supported: ${editCopy.extension}")
            requested.artwork != ArtworkChange.Keep && !engine.supportsCover(backup)
        }
        timer.mark("format check")
        val edit = if (coverSkipped) requested.copy(artwork = ArtworkChange.Keep) else requested

        // Only a cover was asked for: nothing is left to write, and the original stays as it is.
        if (coverSkipped && edit.isEmpty) {
            return Prepared(step(TagWriteStep.Edit) { engine.read(backup) }, true, nothingToWrite = true, backupSha)
        }

        // One parse per file gives its tags, its snapshot and the raw IDs the edit may change.
        val (beforeReading, afterReading) = step(TagWriteStep.Edit) {
            val beforeReading = engine.inspect(backup, edit)
            timer.mark("read backup")
            engine.write(editCopy, edit)
            timer.mark("write tags")
            beforeReading to engine.inspect(editCopy, edit).also { timer.mark("read edit") }
        }

        val before = step(TagWriteStep.VerifyAudio) { probe.probe(backup) }
            ?: throw StepFailure(TagWriteStep.VerifyAudio, "original audio could not be read")
        timer.mark("probe backup")
        val after = step(TagWriteStep.VerifyAudio) { probe.probe(editCopy) }
            ?: throw StepFailure(TagWriteStep.VerifyAudio, "edited copy could not be read as audio")
        timer.mark("probe edit")

        val afterTags = afterReading.tags
        val problems = verifyEdit(
            before = beforeReading.snapshot.copy(audioSha256 = before.sampleSha256),
            after = afterReading.snapshot.copy(audioSha256 = after.sampleSha256),
            beforeTags = beforeReading.tags,
            afterTags = afterTags,
            edit = edit,
            editedRawIds = beforeReading.editedRawIds + afterReading.editedRawIds,
        )
        val tagProblems = problems.filter { it != VerifyProblem.AudioChanged }
        if (tagProblems.isNotEmpty()) throw StepFailure(TagWriteStep.VerifyTags, tagProblems.joinToString("; "))
        if (VerifyProblem.AudioChanged in problems) throw StepFailure(TagWriteStep.VerifyAudio, "audio samples changed")
        if (before.mimeType != after.mimeType) {
            throw StepFailure(TagWriteStep.VerifyAudio, "type changed from ${before.mimeType} to ${after.mimeType}")
        }
        val delta = abs(after.durationMs - before.durationMs)
        if (delta > durationToleranceMs) {
            throw StepFailure(TagWriteStep.VerifyAudio, "duration changed by $delta ms")
        }
        return Prepared(afterTags, coverSkipped, nothingToWrite = false, backupSha)
    }

    /**
     * Steps 5 to 7: journal, write back, verify, restore on failure, clean up. Returns null when the edit is
     * in place, or the failure.
     */
    private fun storeEdit(id: Long, backup: File, editCopy: File, backupSha: String, timer: StepTimer): TagWriteResult.Failed? {
        try {
            // The edited file's hash goes in too: a kill after a complete write-back (before the entry is closed)
            // leaves the original holding the verified edit, which recovery must keep.
            journal.open(id, backup, backupSha, hashFile(editCopy))
        } catch (e: Exception) {
            deleteQuietly(backup, editCopy)
            return TagWriteResult.Failed(TagWriteStep.WriteBack, "journal could not be written: ${describe(e)}", null, e)
        }
        timer.mark("journal")

        val failure: StepFailure? = try {
            // The write-back hashes the bytes it sends; the original is then read back and must match them.
            val sent = step(TagWriteStep.WriteBack) { files.writeBack(editCopy, id) }
            timer.mark("write back")
            val written = step(TagWriteStep.VerifyWritten) { files.sha256Of(id) }
            timer.mark("verify written")
            if (written == sent) null else StepFailure(TagWriteStep.VerifyWritten, "written bytes do not match the edited copy")
        } catch (e: StepFailure) {
            e
        }

        // A write-back that failed before writing anything (no write grant, for example) needs no restore.
        val untouched = failure != null && try {
            files.sha256Of(id) == backupSha
        } catch (_: Exception) {
            false
        }

        if (failure != null && !untouched) {
            val restored = try {
                files.writeBack(backup, id)
                files.sha256Of(id) == backupSha
            } catch (e: Exception) {
                failure.addSuppressed(e)
                false
            }
            if (!restored) {
                deleteQuietly(editCopy)
                return TagWriteResult.Failed(TagWriteStep.Restore, "${failure.message}; restoring the original failed", backup, failure.cause ?: failure)
            }
        }

        try {
            journal.close(id)
        } catch (e: Exception) {
            // The entry outlives this call, so the backup must too: recovery uses it on the next start.
            deleteQuietly(editCopy)
            return TagWriteResult.Failed(TagWriteStep.WriteBack, "journal could not be closed: ${describe(e)}", backup, e)
        }
        deleteQuietly(backup, editCopy)
        return failure?.let {
            val outcome = if (untouched) "original unchanged" else "original restored"
            TagWriteResult.Failed(it.step, "${it.message}; $outcome", null, it.cause)
        }
    }

    /** Milliseconds per step of one write, for [timingLog]. */
    private class StepTimer {
        private val start = System.nanoTime()
        private var last = start
        private val steps = mutableListOf<String>()

        fun mark(step: String) {
            val now = System.nanoTime()
            steps += "$step ${(now - last) / 1_000_000} ms"
            last = now
        }

        fun summary(): String = (steps + "total ${(System.nanoTime() - start) / 1_000_000} ms").joinToString(", ")
    }

    private inline fun <T> step(step: TagWriteStep, block: () -> T): T =
        try {
            block()
        } catch (e: StepFailure) {
            throw e
        } catch (e: Exception) {
            throw StepFailure(step, describe(e), e)
        }

    private fun mkdirs(dir: File) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot create ${dir.path}")
    }

    private fun deleteQuietly(vararg files: File) {
        for (file in files) file.delete()
    }

    private fun describe(e: Exception): String = e.message ?: e.javaClass.simpleName

    companion object {
        /** Log tag of the per-step timings of the save path. */
        const val TIMING_TAG = "TagSaveTiming"
    }
}
