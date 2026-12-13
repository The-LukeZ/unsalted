package com.thelukez.lzmusic.data.tags

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** A write-back that started and was not confirmed: the original may hold any mix of old and new bytes. */
data class JournalEntry(val songId: Long, val backup: File, val expectedSha256: String)

/**
 * One small file per song in [dir], written before the original is touched and deleted once the original
 * is verified. Entries left behind by a killed process are handled by [EditRecovery].
 */
class EditJournal(private val dir: File) {

    /** Records that [backup] (whose hash is [expectedSha256]) holds the song's bytes from before the write. */
    fun open(songId: Long, backup: File, expectedSha256: String) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot create ${dir.path}")
        val temp = File(dir, "$songId$SUFFIX.tmp")
        FileOutputStream(temp).use { output ->
            output.write("$songId\n${backup.absolutePath}\n$expectedSha256\n".toByteArray())
            output.flush()
            output.fd.sync()
        }
        if (!temp.renameTo(entryFile(songId))) {
            temp.delete()
            throw IOException("cannot write journal entry for song $songId")
        }
    }

    fun close(songId: Long) {
        val file = entryFile(songId)
        if (!file.delete() && file.exists()) throw IOException("cannot delete journal entry for song $songId")
    }

    /** Every open entry, ordered by song ID. Unreadable entry files are skipped and kept. */
    fun pending(): List<JournalEntry> =
        dir.listFiles { file -> file.name.endsWith(SUFFIX) }.orEmpty()
            .mapNotNull { parse(it) }
            .sortedBy { it.songId }

    private fun parse(file: File): JournalEntry? {
        val lines = runCatching { file.readLines() }.getOrNull() ?: return null
        if (lines.size < 3) return null
        val songId = lines[0].toLongOrNull() ?: return null
        return JournalEntry(songId, File(lines[1]), lines[2])
    }

    private fun entryFile(songId: Long) = File(dir, "$songId$SUFFIX")

    private companion object {
        const val SUFFIX = ".journal"
    }
}
