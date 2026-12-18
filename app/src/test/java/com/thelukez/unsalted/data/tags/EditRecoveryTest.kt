package com.thelukez.unsalted.data.tags

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EditRecoveryTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var files: FakeMediaFileAccess
    private lateinit var journalDir: File
    private lateinit var journal: EditJournal
    private lateinit var backupDir: File
    private lateinit var recovery: EditRecovery

    private val original = "original bytes".toByteArray()
    private val edited = "edited bytes".toByteArray()

    @Before fun setUp() {
        files = FakeMediaFileAccess()
        files.songs[ID] = original
        journalDir = temp.newFolder()
        journal = EditJournal(journalDir)
        backupDir = temp.newFolder()
        recovery = EditRecovery(journal, files, backupDir)
    }

    private fun backup(name: String = "$ID-backup.mp3", bytes: ByteArray = original) =
        File(backupDir, name).apply { writeBytes(bytes) }

    @Test fun orphanBackupIsSwept() {
        val orphan = backup("7-backup.mp3")

        recovery.recover()

        assertFalse(orphan.exists())
    }

    @Test fun sweepCountsTheFilesItDeletes() {
        backup("7-backup.mp3")
        backup("8-backup.flac")

        assertEquals(2, recovery.sweepOrphanBackups())
        assertEquals(0, recovery.sweepOrphanBackups())
        assertEquals(emptyList<String>(), backupDir.list()!!.toList())
    }

    @Test fun backupNamedByJournalIsKept() {
        val kept = backup()
        val orphan = backup("7-backup.mp3")
        journal.open(ID, kept, sha256(original))

        assertEquals(1, recovery.sweepOrphanBackups())

        assertTrue(kept.exists())
        assertFalse(orphan.exists())
    }

    @Test fun backupOfAFailedRecoveryIsKept() {
        val kept = backup()
        journal.open(ID, kept, sha256(original))
        files.songs[ID] = "half written".toByteArray()
        files.failAlways(FakeMediaFileAccess.Op.WriteBack)

        val results = recovery.recover()

        assertTrue(results.toString(), results.single() is RecoveryResult.Failed)
        assertTrue(kept.exists())
    }

    /** An entry file that cannot be parsed may still name the only good copy, so nothing is swept. */
    @Test fun nothingIsSweptWhileAnEntryIsUnreadable() {
        val orphan = backup("7-backup.mp3")
        File(journalDir, "$ID.journal").writeText("garbage")

        assertEquals(0, recovery.sweepOrphanBackups())

        assertTrue(orphan.exists())
    }

    @Test fun deletedSongClosesItsEntry() {
        val backup = backup()
        journal.open(ID, backup, sha256(original))
        files.songs.remove(ID)

        val results = recovery.recover()

        assertEquals(listOf<RecoveryResult>(RecoveryResult.SongGone(ID)), results)
        assertEquals(emptyList<JournalEntry>(), journal.pending())
        assertFalse(backup.exists())
    }

    /** A file that cannot be opened is not a deleted song while MediaStore still has a row for it. */
    @Test fun unreadableSongWithARowIsNotGone() {
        val backup = backup()
        journal.open(ID, backup, sha256(original))
        files.songs.remove(ID)
        files.displayNames[ID] = "song.mp3"

        val result = recovery.recover().single()

        assertTrue(result.toString(), result is RecoveryResult.Failed)
        assertTrue(backup.exists())
        assertEquals(1, journal.pending().size)
    }

    /** A trashed or pending song hides from a plain query but can be restored: its backup must stay. */
    @Test fun trashedOrPendingSongIsNotGone() {
        val backup = backup()
        journal.open(ID, backup, sha256(original))
        files.songs.remove(ID)
        files.hiddenRows += ID

        val result = recovery.recover().single()

        assertTrue(result.toString(), result is RecoveryResult.Failed)
        assertTrue(backup.exists())
        assertEquals(1, journal.pending().size)
    }

    @Test fun originalMatchingTheEditedHashIsKept() {
        val backup = backup()
        journal.open(ID, backup, sha256(original), sha256(edited))
        files.songs[ID] = edited

        val results = recovery.recover()

        assertEquals(listOf<RecoveryResult>(RecoveryResult.AlreadyIntact(ID)), results)
        assertArrayEquals(edited, files.songs.getValue(ID))
        assertEquals(emptyList<JournalEntry>(), journal.pending())
        assertFalse(backup.exists())
    }

    @Test fun halfWrittenOriginalIsRestoredEvenWithAnEditedHash() {
        val backup = backup()
        journal.open(ID, backup, sha256(original), sha256(edited))
        files.songs[ID] = "half writ".toByteArray()

        val results = recovery.recover()

        assertEquals(listOf<RecoveryResult>(RecoveryResult.Restored(ID)), results)
        assertArrayEquals(original, files.songs.getValue(ID))
    }

    @Test fun oldThreeLineEntryStillParsesAndRecovers() {
        val backup = backup()
        File(journalDir, "$ID.journal").writeText("$ID\n${backup.absolutePath}\n${sha256(original)}\n")
        files.songs[ID] = "half written".toByteArray()

        val entry = journal.pending().single()
        assertEquals(null, entry.editedSha256)
        assertEquals(listOf<RecoveryResult>(RecoveryResult.Restored(ID)), recovery.recover())
        assertArrayEquals(original, files.songs.getValue(ID))
    }

    @Test fun editedHashRoundTripsThroughTheJournal() {
        journal.open(ID, backup(), sha256(original), sha256(edited))

        assertEquals(sha256(edited), journal.pending().single().editedSha256)
    }

    private companion object {
        const val ID = 42L
    }
}
