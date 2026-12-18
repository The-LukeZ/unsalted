package com.thelukez.unsalted.data.tags

import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.FieldChange
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.domain.tags.sha256Hex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SafeTagWriterTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var files: FakeMediaFileAccess
    private lateinit var engine: FakeTagEngine
    private lateinit var journal: EditJournal
    private lateinit var journalDir: File
    private lateinit var workDir: File
    private lateinit var backupDir: File
    private lateinit var writer: SafeTagWriter

    // What the fake probe reports for the edit copy; the backup always probes as an unchanged mp3.
    private var editMime: String? = "audio/mpeg"
    private var editDurationDeltaMs = 0L
    private var editProbesNull = false

    private val probe = AudioProbe { file ->
        val isEdit = file.name.contains("-edit")
        if (isEdit && editProbesNull) return@AudioProbe null
        AudioProbeResult(
            mimeType = if (isEdit) editMime else "audio/mpeg",
            durationMs = 180_000L + if (isEdit) editDurationDeltaMs else 0L,
            sampleSha256 = sha256(FakeTagEngine.parse(file).second),
        )
    }

    private val original = FakeTagEngine.encode(
        mapOf(TagField.Title to "Old", TagField.Artist to "Someone"),
        "audio body bytes".toByteArray(),
    )
    private val target = TagTarget(songId = ID, displayName = "song.mp3")
    private val titleEdit = TagEdit(mapOf(TagField.Title to FieldChange.Set("New")))

    @Before fun setUp() {
        files = FakeMediaFileAccess()
        files.songs[ID] = original
        files.displayNames[ID] = "song.mp3"
        engine = FakeTagEngine()
        journalDir = temp.newFolder()
        journal = EditJournal(journalDir)
        workDir = temp.newFolder()
        backupDir = temp.newFolder()
        writer = SafeTagWriter(engine, files, probe, journal, workDir, backupDir)
    }

    private fun currentTitle(): String? = FakeTagEngine.parse(files.songs.getValue(ID)).first[TagField.Title]

    private fun assertOriginalUntouched() = assertArrayEquals(original, files.songs.getValue(ID))

    private fun assertNoTempFiles() {
        assertEquals(emptyList<String>(), workDir.list()!!.toList())
        assertEquals(emptyList<String>(), backupDir.list()!!.toList())
    }

    @Test fun successWritesEditedBytesAndCleansUp() {
        val result = writer.write(target, titleEdit)

        assertTrue(result.toString(), result is TagWriteResult.Success)
        result as TagWriteResult.Success
        assertEquals("New", result.tags.values[TagField.Title])
        assertEquals("Someone", result.tags.values[TagField.Artist])
        assertEquals("song.mp3", result.displayName)
        assertEquals("New", currentTitle())
        assertNoTempFiles()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    /** Phone bug (WAV INFO): a cover the format cannot store is skipped, the rest of the edit is written. */
    @Test fun coverIsSkippedWhenTheFormatCannotStoreOne() {
        engine.coverSupported = false
        val edit = titleEdit.copy(artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3)))

        val result = writer.write(target, edit)

        assertTrue(result.toString(), result is TagWriteResult.Success)
        assertTrue((result as TagWriteResult.Success).coverSkipped)
        assertEquals("New", currentTitle())
        assertEquals(null, FakeTagEngine.cover(files.songs.getValue(ID)))
        assertNoTempFiles()
    }

    /** Review finding: a cover-only edit on a format without covers is skipped, not failed, and nothing is copied. */
    @Test fun coverOnlyEditIsSkippedWithoutTouchingTheFile() {
        files.directory = temp.newFolder()
        engine.coverSupported = false
        val edit = TagEdit(fields = emptyMap(), artwork = ArtworkChange.Remove)

        val result = writer.write(target, edit)

        assertTrue(result.toString(), result is TagWriteResult.Success)
        result as TagWriteResult.Success
        assertTrue(result.coverSkipped)
        assertEquals("Old", result.tags.values[TagField.Title])
        assertEquals("song.mp3", result.displayName)
        assertEquals(0, files.copyCount)
        assertOriginalUntouched()
        assertNoTempFiles()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    /** When the original cannot be read in place, the check runs on the backup; the song is still skipped. */
    @Test fun coverOnlyEditIsSkippedWhenTheOriginalHasNoPath() {
        files.displayNames.remove(ID)
        engine.coverSupported = false

        val result = writer.write(target, TagEdit(fields = emptyMap(), artwork = ArtworkChange.Remove))

        assertTrue(result.toString(), result is TagWriteResult.Success)
        assertTrue((result as TagWriteResult.Success).coverSkipped)
        assertEquals("Old", result.tags.values[TagField.Title])
        assertOriginalUntouched()
        assertNoTempFiles()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    @Test fun supportedCoverIsNotReportedSkipped() {
        val result = writer.write(target, titleEdit.copy(artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))

        assertFalse((result as TagWriteResult.Success).coverSkipped)
        assertEquals(byteArrayOf(1, 2, 3).sha256Hex(), FakeTagEngine.cover(files.songs.getValue(ID)))
    }

    @Test fun copyFailureLeavesOriginal() {
        files.failOnce(FakeMediaFileAccess.Op.CopyTo)

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.Copy)
        assertOriginalUntouched()
        assertNoTempFiles()
    }

    @Test fun shortBackupCopyIsRejected() {
        files.truncateNextCopy = true
        val writeBacks = mutableListOf<String>()
        files.onWriteBack = { source, _ -> writeBacks += source.name }

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.Copy)
        assertEquals(emptyList<String>(), writeBacks)
        assertOriginalUntouched()
        assertNoTempFiles()
    }

    @Test fun engineWriteFailureLeavesOriginal() {
        engine.throwOnWrite = true

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.Edit)
        assertOriginalUntouched()
        assertNoTempFiles()
    }

    /** Phone bug: a failed write left no stack trace, so the failure keeps its exception for the log. */
    @Test fun failureKeepsTheExceptionThatCausedIt() {
        engine.throwOnWrite = true

        val result = writer.write(target, titleEdit) as TagWriteResult.Failed

        assertTrue(result.cause.toString(), result.cause is TagEngineException)
    }

    @Test fun unsupportedFormatLeavesOriginal() {
        val result = writer.write(TagTarget(ID, "song.ogg"), titleEdit)

        assertFailed(result, TagWriteStep.Edit)
        assertOriginalUntouched()
        assertNoTempFiles()
    }

    @Test fun otherFieldChangeIsRejected() {
        engine.corruptField = TagField.Artist

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.VerifyTags)
        assertOriginalUntouched()
        assertNoTempFiles()
    }

    @Test fun durationChangeOver250msIsRejected() {
        editDurationDeltaMs = 251

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.VerifyAudio)
        assertOriginalUntouched()
        assertNoTempFiles()
    }

    @Test fun durationChangeWithinToleranceIsAccepted() {
        editDurationDeltaMs = -250

        assertTrue(writer.write(target, titleEdit) is TagWriteResult.Success)
    }

    @Test fun mimeChangeIsRejected() {
        editMime = "audio/mp4"

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.VerifyAudio)
        assertOriginalUntouched()
    }

    @Test fun unreadableEditCopyIsRejected() {
        editProbesNull = true

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.VerifyAudio)
        assertOriginalUntouched()
    }

    @Test fun audioSampleChangeIsRejected() {
        engine.corruptAudio = true

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.VerifyAudio)
        assertOriginalUntouched()
        assertNoTempFiles()
    }

    @Test fun writeBackFailureRestoresBackup() {
        files.failOnce(FakeMediaFileAccess.Op.WriteBack)

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.WriteBack)
        assertEquals(null, (result as TagWriteResult.Failed).backupKeptAt)
        assertOriginalUntouched()
        assertNoTempFiles()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    @Test fun writeBackThatWroteNothingSkipsRestore() {
        // Like a missing write grant: every write-back throws before writing.
        files.failAlways(FakeMediaFileAccess.Op.WriteBack)
        val writeBacks = mutableListOf<String>()
        files.onWriteBack = { source, _ -> writeBacks += source.name }

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.WriteBack)
        assertEquals(null, (result as TagWriteResult.Failed).backupKeptAt)
        assertEquals(listOf("$ID-edit.mp3"), writeBacks)
        assertOriginalUntouched()
        assertNoTempFiles()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    @Test fun hashMismatchRestoresBackup() {
        files.corruptNextWriteBack = "half written".toByteArray()

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.VerifyWritten)
        assertOriginalUntouched()
        assertNoTempFiles()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    @Test fun restoreFailureKeepsBackupInBackupDir() {
        // The edit write-back leaves wrong bytes, then the restore throws.
        files.corruptNextWriteBack = "half written".toByteArray()
        files.failOnce(FakeMediaFileAccess.Op.WriteBack, skip = 1)

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.Restore)
        val kept = (result as TagWriteResult.Failed).backupKeptAt
        assertNotNull(kept)
        assertEquals(backupDir, kept!!.parentFile)
        assertArrayEquals(original, kept.readBytes())
        assertEquals(emptyList<String>(), workDir.list()!!.toList())
        val entry = journal.pending().single()
        assertEquals(Triple(ID, kept, sha256(original)), Triple(entry.songId, entry.backup, entry.expectedSha256))
        assertNotNull(entry.editedSha256)
    }

    @Test fun keptBackupIsNeverOverwritten() {
        files.corruptNextWriteBack = "half written".toByteArray()
        files.failOnce(FakeMediaFileAccess.Op.WriteBack, skip = 1)
        val kept = (writer.write(target, titleEdit) as TagWriteResult.Failed).backupKeptAt!!
        files.songs[ID] = "damaged".toByteArray()

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.Copy)
        assertArrayEquals(original, kept.readBytes())
    }

    @Test fun renameFailureKeepsTags() {
        files.failOnce(FakeMediaFileAccess.Op.Rename)

        val result = writer.write(target, titleEdit.copy(fileBaseName = "renamed"))

        assertTrue(result.toString(), result is TagWriteResult.RenameFailed)
        assertEquals("New", (result as TagWriteResult.RenameFailed).tags.values[TagField.Title])
        assertEquals(null, result.actualName)
        assertEquals("New", currentTitle())
        assertNoTempFiles()
    }

    @Test fun renameUsesOriginalExtension() {
        val result = writer.write(target, titleEdit.copy(fileBaseName = "renamed"))

        assertEquals("renamed.mp3", (result as TagWriteResult.Success).displayName)
        assertEquals("renamed.mp3", files.displayNames[ID])
    }

    @Test fun unchangedBaseNameIsNotRenamed() {
        files.failAlways(FakeMediaFileAccess.Op.Rename)

        val result = writer.write(target, titleEdit.copy(fileBaseName = "song"))

        assertEquals("song.mp3", (result as TagWriteResult.Success).displayName)
    }

    @Test fun adjustedRenameIsReported() {
        files.adjustedName = "x (1).mp3"

        val result = writer.write(target, titleEdit.copy(fileBaseName = "x"))

        assertTrue(result.toString(), result is TagWriteResult.RenameFailed)
        assertEquals("x (1).mp3", (result as TagWriteResult.RenameFailed).actualName)
        assertTrue(result.message, result.message.contains("x (1).mp3"))
        assertEquals("New", result.tags.values[TagField.Title])
        assertEquals("New", currentTitle())
    }

    @Test fun tempFilesKeepExtension() {
        val seenWriteBack = mutableListOf<String>()
        files.onWriteBack = { source, _ -> seenWriteBack += source.name }

        writer.write(TagTarget(ID, "song.FLAC"), titleEdit)

        assertTrue(engine.touchedFiles.isNotEmpty())
        assertTrue(engine.touchedFiles.toString(), engine.touchedFiles.all { it.endsWith(".FLAC") })
        assertEquals(listOf("$ID-edit.FLAC"), seenWriteBack)
    }

    /** Save speed: the edit copy comes out of the same read of the original as the backup. */
    @Test fun editCopyIsMadeInTheBackupPass() {
        writer.write(target, titleEdit)

        assertEquals(listOf("$ID-backup.mp3" to "$ID-edit.mp3"), files.copies)
    }

    /**
     * Save speed: the backup is hashed once (for the check against the original and for the journal) and the edit
     * copy once (for the journal, before the write-back); the original is still read twice, before and after the
     * write-back.
     */
    @Test fun localFilesAreHashedOnce() {
        val hashed = mutableListOf<String>()
        writer = SafeTagWriter(engine, files, probe, journal, workDir, backupDir, hashFile = { file ->
            hashed += file.name
            sha256(file)
        })

        assertTrue(writer.write(target, titleEdit) is TagWriteResult.Success)

        assertEquals(listOf("$ID-backup.mp3", "$ID-edit.mp3"), hashed)
        assertEquals(2, files.sha256OfCount)
    }

    /** Save speed: one timing line per write names every step, so a phone run shows where the time goes. */
    @Test fun timingLogNamesEveryStep() {
        val lines = mutableListOf<String>()
        writer = SafeTagWriter(engine, files, probe, journal, workDir, backupDir, timingLog = { lines += it })

        writer.write(target, titleEdit.copy(fileBaseName = "renamed"))

        val line = lines.single()
        val steps = listOf("copy", "check backup", "format check", "read backup", "write tags", "read edit", "probe backup", "probe edit",
            "journal", "write back", "verify written", "rename", "total")
        for (step in steps) assertTrue(line, line.contains("$step "))
        assertTrue(line, line.startsWith("song $ID: ") && line.endsWith("Success"))
    }

    /** Save speed: the tags, snapshot and raw IDs of each file come from one parse. */
    @Test fun eachFileIsParsedOnceForVerification() {
        assertTrue(writer.write(target, titleEdit) is TagWriteResult.Success)

        assertEquals(listOf("$ID-backup.mp3", "$ID-edit.mp3"), engine.inspectedFiles)
        assertEquals(0, engine.separateReads)
    }

    @Test fun journalOpenBeforeWriteBackAndClosedAfter() {
        val pendingDuringWriteBack = mutableListOf<List<JournalEntry>>()
        files.onWriteBack = { _, _ -> pendingDuringWriteBack += journal.pending() }

        writer.write(target, titleEdit)

        assertEquals(1, pendingDuringWriteBack.size)
        val entry = pendingDuringWriteBack.single().single()
        assertEquals(ID, entry.songId)
        assertEquals(File(backupDir, "$ID-backup.mp3"), entry.backup)
        assertEquals(sha256(original), entry.expectedSha256)
        assertEquals(sha256(FakeTagEngine.encode(mapOf(TagField.Title to "New", TagField.Artist to "Someone"), "audio body bytes".toByteArray())), entry.editedSha256)
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    /**
     * The edit was written and verified, then closing the journal failed. The entry stays, so the next recovery finds
     * the original holding the edited bytes and must keep the edit, not undo it from the backup.
     */
    @Test fun failedJournalCloseAfterVerifiedWriteKeepsEdit() {
        val failing = object : EditJournal(journalDir) {
            override fun close(songId: Long) = throw IOException("injected close failure")
        }
        writer = SafeTagWriter(engine, files, probe, failing, workDir, backupDir)

        val result = writer.write(target, titleEdit)

        assertFailed(result, TagWriteStep.WriteBack)
        assertEquals("New", currentTitle())
        val backup = File(backupDir, "$ID-backup.mp3")
        assertTrue(backup.exists())
        assertEquals(1, journal.pending().size)

        val results = EditRecovery(journal, files, backupDir).recover()

        assertEquals(listOf<RecoveryResult>(RecoveryResult.AlreadyIntact(ID)), results)
        assertEquals("New", currentTitle())
        assertEquals(emptyList<JournalEntry>(), journal.pending())
        assertFalse(backup.exists())
    }

    @Test fun recoveryRestoresHalfWrittenOriginal() {
        val backup = File(backupDir, "$ID-backup.mp3").apply { writeBytes(original) }
        journal.open(ID, backup, sha256(original))
        files.songs[ID] = "half written".toByteArray()

        val results = EditRecovery(journal, files, backupDir).recover()

        assertEquals(listOf<RecoveryResult>(RecoveryResult.Restored(ID)), results)
        assertOriginalUntouched()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
        assertFalse(backup.exists())
    }

    @Test fun recoveryClosesEntryWhenOriginalAlreadyMatches() {
        val backup = File(backupDir, "$ID-backup.mp3").apply { writeBytes(original) }
        journal.open(ID, backup, sha256(original))
        files.failAlways(FakeMediaFileAccess.Op.WriteBack)

        val results = EditRecovery(journal, files, backupDir).recover()

        assertEquals(listOf<RecoveryResult>(RecoveryResult.AlreadyIntact(ID)), results)
        assertOriginalUntouched()
        assertEquals(emptyList<JournalEntry>(), journal.pending())
        assertFalse(backup.exists())
    }

    @Test fun failedRecoveryKeepsBackupAndEntry() {
        val backup = File(backupDir, "$ID-backup.mp3").apply { writeBytes(original) }
        journal.open(ID, backup, sha256(original))
        files.songs[ID] = "half written".toByteArray()
        files.failAlways(FakeMediaFileAccess.Op.WriteBack)

        val result = EditRecovery(journal, files, backupDir).recover().single()

        assertTrue(result.toString(), result is RecoveryResult.Failed)
        assertEquals(backup, (result as RecoveryResult.Failed).backupKeptAt)
        assertTrue(backup.exists())
        assertEquals(1, journal.pending().size)
    }

    @Test fun noTempFilesLeftAfterAnyOutcome() {
        val scenarios: List<Pair<String, () -> Unit>> = listOf(
            "success" to {},
            "copy" to { files.failOnce(FakeMediaFileAccess.Op.CopyTo) },
            "short copy" to { files.truncateNextCopy = true },
            "engine write" to { engine.throwOnWrite = true },
            "other field" to { engine.corruptField = TagField.Artist },
            "audio" to { engine.corruptAudio = true },
            "duration" to { editDurationDeltaMs = 1_000 },
            "mime" to { editMime = "audio/flac" },
            "probe null" to { editProbesNull = true },
            "write back" to { files.failOnce(FakeMediaFileAccess.Op.WriteBack) },
            "write back never writes" to { files.failAlways(FakeMediaFileAccess.Op.WriteBack) },
            // The first hash read checks the backup; the second verifies the written bytes.
            "hash check" to { files.failOnce(FakeMediaFileAccess.Op.Sha256Of, skip = 1) },
            "hash mismatch" to { files.corruptNextWriteBack = "bad".toByteArray() },
            "restore" to {
                files.corruptNextWriteBack = "bad".toByteArray()
                files.failOnce(FakeMediaFileAccess.Op.WriteBack, skip = 1)
            },
            "rename" to { files.failOnce(FakeMediaFileAccess.Op.Rename) },
        )
        for ((name, inject) in scenarios) {
            setUp()
            editMime = "audio/mpeg"
            editDurationDeltaMs = 0
            editProbesNull = false
            inject()

            val result = writer.write(target, titleEdit.copy(fileBaseName = "renamed"))

            assertEquals(name, emptyList<String>(), workDir.list()!!.toList())
            val kept = (result as? TagWriteResult.Failed)?.backupKeptAt
            assertEquals(name, listOfNotNull(kept?.name), backupDir.list()!!.toList())
            assertEquals(name, name == "restore", kept != null)
        }
    }

    private fun assertFailed(result: TagWriteResult, step: TagWriteStep) {
        assertTrue(result.toString(), result is TagWriteResult.Failed)
        assertEquals(result.toString(), step, (result as TagWriteResult.Failed).step)
    }

    private companion object {
        const val ID = 42L
    }
}
