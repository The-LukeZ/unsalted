package com.thelukez.unsalted.data.tags

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * A write-back that started and was not confirmed: the original may hold any mix of old and new bytes. [expectedSha256]
 * is the hash of [backup] (the bytes from before the write); [editedSha256] is the hash of the verified edited file
 * that was about to be written, or null for an entry written before it was recorded. The original is intact when it
 * matches either.
 */
data class JournalEntry(
    val songId: Long,
    val backup: File,
    val expectedSha256: String,
    val editedSha256: String? = null,
)

/**
 * One small file per song in [dir], written before the original is touched and deleted once the original
 * is verified. Entries left behind by a killed process are handled by [EditRecovery].
 */
open class EditJournal(private val dir: File) {

    /**
     * Records that [backup] (whose hash is [expectedSha256]) holds the song's bytes from before the write, and that
     * the write-back sends bytes whose hash is [editedSha256], when known.
     */
    fun open(songId: Long, backup: File, expectedSha256: String, editedSha256: String? = null) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot create ${dir.path}")
        val temp = File(dir, "$songId$SUFFIX.tmp")
        FileOutputStream(temp).use { output ->
            val edited = editedSha256?.let { "$it\n" }.orEmpty()
            output.write("$songId\n${backup.absolutePath}\n$expectedSha256\n$edited".toByteArray())
            output.flush()
            output.fd.sync()
        }
        if (!temp.renameTo(entryFile(songId))) {
            temp.delete()
            throw IOException("cannot write journal entry for song $songId")
        }
    }

    open fun close(songId: Long) {
        val file = entryFile(songId)
        if (!file.delete() && file.exists()) throw IOException("cannot delete journal entry for song $songId")
    }

    /** Every open entry, ordered by song ID. Unreadable entry files are skipped and kept. */
    fun pending(): List<JournalEntry> =
        dir.listFiles { file -> file.name.endsWith(SUFFIX) }.orEmpty()
            .mapNotNull { parse(it) }
            .sortedBy { it.songId }

    /** True when an entry file exists that [pending] cannot read: it may still name a backup that must be kept. */
    fun hasUnreadableEntries(): Boolean =
        dir.listFiles { file -> file.name.endsWith(SUFFIX) }.orEmpty().any { parse(it) == null }

    private fun parse(file: File): JournalEntry? {
        val lines = runCatching { file.readLines() }.getOrNull() ?: return null
        if (lines.size < 3) return null
        val songId = lines[0].toLongOrNull() ?: return null
        return JournalEntry(songId, File(lines[1]), lines[2], lines.getOrNull(3)?.takeIf { it.isNotEmpty() })
    }

    private fun entryFile(songId: Long) = File(dir, "$songId$SUFFIX")

    private companion object {
        const val SUFFIX = ".journal"
    }
}
