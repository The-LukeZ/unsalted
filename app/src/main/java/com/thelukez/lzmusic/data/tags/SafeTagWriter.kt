package com.thelukez.lzmusic.data.tags

import com.thelukez.lzmusic.domain.tags.ArtworkChange
import com.thelukez.lzmusic.domain.tags.AudioTags
import com.thelukez.lzmusic.domain.tags.TagEdit
import com.thelukez.lzmusic.domain.tags.TagSnapshot
import com.thelukez.lzmusic.domain.tags.VerifyProblem
import com.thelukez.lzmusic.domain.tags.verifyEdit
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
 */
class SafeTagWriter(
    private val engine: TagEngine,
    private val files: MediaFileAccess,
    private val probe: AudioProbe,
    private val journal: EditJournal,
    private val workDir: File,
    private val backupDir: File,
    private val durationToleranceMs: Long = 250,
) {
    private class StepFailure(val step: TagWriteStep, message: String, cause: Throwable? = null) : Exception(message, cause)

    fun write(target: TagTarget, edit: TagEdit): TagWriteResult = synchronized(journal) {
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

        val (tags, coverSkipped, nothingToWrite) = try {
            prepare(id, backup, editCopy, edit)
        } catch (e: StepFailure) {
            deleteQuietly(backup, editCopy)
            return TagWriteResult.Failed(e.step, e.message.orEmpty(), null, e.cause)
        }
        if (nothingToWrite) {
            deleteQuietly(backup, editCopy)
            return TagWriteResult.Success(tags, target.displayName, coverSkipped)
        }

        val stored = storeEdit(id, backup, editCopy)
        if (stored != null) return stored

        if (edit.fileBaseName == null) return TagWriteResult.Success(tags, target.displayName, coverSkipped)
        val baseName = target.displayName.substringBeforeLast('.')
        if (edit.fileBaseName == baseName) return TagWriteResult.Success(tags, target.displayName, coverSkipped)
        val requested = edit.fileBaseName + suffix
        return try {
            val actual = files.rename(id, requested)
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

    /** What [prepare] found: the edited [tags], whether a cover change was left out, and whether no change is left to write. */
    private data class Prepared(val tags: AudioTags, val coverSkipped: Boolean, val nothingToWrite: Boolean = false)

    /**
     * Steps 1 to 4: backup, edit copy, verify tags and audio. Returns the edited tags, and whether a cover change
     * was left out because the format cannot store a cover.
     */
    private fun prepare(id: Long, backup: File, editCopy: File, requested: TagEdit): Prepared {
        step(TagWriteStep.Copy) {
            mkdirs(backupDir)
            mkdirs(workDir)
            files.copyTo(id, backup)
            // Every later check is relative to the backup, so it must equal the original byte for byte.
            if (files.sha256Of(id) != sha256(backup)) {
                throw StepFailure(TagWriteStep.Copy, "backup does not match the original")
            }
            backup.copyTo(editCopy, overwrite = true)
        }

        // A cover the format cannot store is left out; the rest of the edit still applies.
        val coverSkipped = step(TagWriteStep.Edit) {
            if (!engine.supports(editCopy)) throw StepFailure(TagWriteStep.Edit, "format not supported: ${editCopy.extension}")
            requested.artwork != ArtworkChange.Keep && !engine.supportsCover(backup)
        }
        val edit = if (coverSkipped) requested.copy(artwork = ArtworkChange.Keep) else requested

        // Only a cover was asked for: nothing is left to write, and the original stays as it is.
        if (coverSkipped && edit.isEmpty) return Prepared(step(TagWriteStep.Edit) { engine.read(backup) }, true, nothingToWrite = true)

        val (beforeTags, beforeSnapshot, afterTags, afterSnapshot, rawIds) = step(TagWriteStep.Edit) {
            val beforeTags = engine.read(backup)
            val beforeSnapshot = engine.snapshot(backup)
            engine.write(editCopy, edit)
            EditReads(beforeTags, beforeSnapshot, engine.read(editCopy), engine.snapshot(editCopy), engine.editedRawIds(backup, editCopy, edit))
        }

        val before = step(TagWriteStep.VerifyAudio) { probe.probe(backup) }
            ?: throw StepFailure(TagWriteStep.VerifyAudio, "original audio could not be read")
        val after = step(TagWriteStep.VerifyAudio) { probe.probe(editCopy) }
            ?: throw StepFailure(TagWriteStep.VerifyAudio, "edited copy could not be read as audio")

        val problems = verifyEdit(
            before = beforeSnapshot.copy(audioSha256 = before.sampleSha256),
            after = afterSnapshot.copy(audioSha256 = after.sampleSha256),
            beforeTags = beforeTags,
            afterTags = afterTags,
            edit = edit,
            editedRawIds = rawIds,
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
        return Prepared(afterTags, coverSkipped)
    }

    /**
     * Steps 5 to 7: journal, write back, verify, restore on failure, clean up. Returns null when the edit is
     * in place, or the failure.
     */
    private fun storeEdit(id: Long, backup: File, editCopy: File): TagWriteResult.Failed? {
        val backupSha = try {
            sha256(backup).also { journal.open(id, backup, it) }
        } catch (e: Exception) {
            deleteQuietly(backup, editCopy)
            return TagWriteResult.Failed(TagWriteStep.WriteBack, "journal could not be written: ${describe(e)}", null, e)
        }

        val failure: StepFailure? = try {
            step(TagWriteStep.WriteBack) { files.writeBack(editCopy, id) }
            val written = step(TagWriteStep.VerifyWritten) { files.sha256Of(id) }
            if (written == sha256(editCopy)) null else StepFailure(TagWriteStep.VerifyWritten, "written bytes do not match the edited copy")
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

    private data class EditReads(
        val beforeTags: AudioTags,
        val beforeSnapshot: TagSnapshot,
        val afterTags: AudioTags,
        val afterSnapshot: TagSnapshot,
        val rawIds: Set<String>,
    )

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
}
