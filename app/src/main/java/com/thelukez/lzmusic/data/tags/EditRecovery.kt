package com.thelukez.lzmusic.data.tags

import java.io.File

sealed interface RecoveryResult {
    val songId: Long

    /** The original already held its bytes from before the write; the entry was closed. */
    data class AlreadyIntact(override val songId: Long) : RecoveryResult

    /** The original was written back from the backup and verified. */
    data class Restored(override val songId: Long) : RecoveryResult

    /** The original could not be restored. The backup and the journal entry stay for a later attempt. */
    data class Failed(override val songId: Long, val message: String, val backupKeptAt: File) : RecoveryResult
}

/**
 * Finishes write-backs that a killed process left open: every pending [EditJournal] entry ends with the
 * original holding its bytes from before the write. Blocking; call on an IO thread, on app start and before
 * every batch.
 */
class EditRecovery(private val journal: EditJournal, private val files: MediaFileAccess) {

    fun recover(): List<RecoveryResult> = synchronized(journal) {
        journal.pending().map { recover(it) }
    }

    private fun recover(entry: JournalEntry): RecoveryResult {
        val id = entry.songId
        return try {
            if (files.sha256Of(id) == entry.expectedSha256) {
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
            RecoveryResult.Failed(id, e.message ?: e.javaClass.simpleName, entry.backup)
        }
    }

    private fun close(entry: JournalEntry) {
        journal.close(entry.songId)
        entry.backup.delete()
    }
}
