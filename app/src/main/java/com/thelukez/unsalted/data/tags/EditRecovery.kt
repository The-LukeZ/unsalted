package com.thelukez.unsalted.data.tags

import java.io.File
import java.io.FileNotFoundException

sealed interface RecoveryResult {
    val songId: Long

    /** The original already held its bytes from before the write, or the verified edit; the entry was closed. */
    data class AlreadyIntact(override val songId: Long) : RecoveryResult

    /** The original was written back from the backup and verified. */
    data class Restored(override val songId: Long) : RecoveryResult

    /** The song no longer exists (MediaStore has no row and the file cannot be opened); the entry and backup were removed. */
    data class SongGone(override val songId: Long) : RecoveryResult

    /** The original could not be restored. The backup and the journal entry stay for a later attempt. */
    data class Failed(override val songId: Long, val message: String, val backupKeptAt: File) : RecoveryResult
}

/**
 * Finishes write-backs that a killed process left open: every pending [EditJournal] entry ends with the
 * original holding its bytes from before the write, or the verified edit when the process died after it was
 * written. Then deletes backups that no entry names. Blocking; call on an IO thread, on app start and before
 * every batch. [backupDir] is where [SafeTagWriter] keeps its backups.
 */
class EditRecovery(
    private val journal: EditJournal,
    private val files: MediaFileAccess,
    private val backupDir: File,
) {

    fun recover(): List<RecoveryResult> = synchronized(journal) {
        val results = journal.pending().map { recover(it) }
        sweepOrphanBackups()
        results
    }

    /**
     * Deletes the files in [backupDir] that no pending journal entry names (a backup whose entry was never written,
     * or whose edit finished but whose cleanup was killed) and returns how many it deleted. Does nothing while an
     * entry file cannot be read, because that entry may still name the only good copy of a song.
     */
    fun sweepOrphanBackups(): Int = synchronized(journal) {
        if (journal.hasUnreadableEntries()) return 0
        val named = journal.pending().map { it.backup.absoluteFile.normalize() }.toSet()
        backupDir.listFiles { file -> file.isFile }.orEmpty()
            .filter { it.absoluteFile.normalize() !in named }
            .count { it.delete() }
    }

    private fun recover(entry: JournalEntry): RecoveryResult {
        val id = entry.songId
        return try {
            val current = files.sha256Of(id)
            if (current == entry.expectedSha256 || current == entry.editedSha256) {
                close(entry)
                RecoveryResult.AlreadyIntact(id)
            } else {
                if (!entry.backup.isFile) {
                    return RecoveryResult.Failed(id, "backup ${entry.backup.path} is missing", entry.backup)
                }
                if (sha256(entry.backup) != entry.expectedSha256) {
                    return RecoveryResult.Failed(id, "backup ${entry.backup.path} does not match its journal entry", entry.backup)
                }
                files.writeBack(entry.backup, id)
                if (files.sha256Of(id) != entry.expectedSha256) {
                    return RecoveryResult.Failed(id, "restored bytes do not match the backup", entry.backup)
                }
                close(entry)
                RecoveryResult.Restored(id)
            }
        } catch (e: Exception) {
            if (e is FileNotFoundException && isGone(id)) return closeGone(entry)
            RecoveryResult.Failed(id, e.message ?: e.javaClass.simpleName, entry.backup)
        }
    }

    /**
     * A file that cannot be opened is not enough to call the song deleted (a permission problem looks the same, and
     * the backup may then be needed): MediaStore must have no row for it either, not even a trashed or pending one.
     */
    private fun isGone(songId: Long): Boolean =
        try {
            !files.hasRow(songId)
        } catch (_: Exception) {
            false
        }

    private fun closeGone(entry: JournalEntry): RecoveryResult =
        try {
            close(entry)
            RecoveryResult.SongGone(entry.songId)
        } catch (e: Exception) {
            RecoveryResult.Failed(entry.songId, e.message ?: e.javaClass.simpleName, entry.backup)
        }

    private fun close(entry: JournalEntry) {
        journal.close(entry.songId)
        entry.backup.delete()
    }
}
