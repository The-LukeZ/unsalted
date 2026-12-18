package com.thelukez.unsalted.data.tags

import android.util.Log
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.artwork.ArtworkVersions
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.FieldChange
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.domain.tags.sha256Hex
import com.thelukez.unsalted.playback.EditHold
import com.thelukez.unsalted.playback.PlayerState
import com.thelukez.unsalted.testing.FakeLibraryRepository
import com.thelukez.unsalted.testing.FakeMediaRescanner
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.testing.song
import com.thelukez.unsalted.testing.songEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TagEditCoordinatorTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var db: UnsaltedDatabase
    private lateinit var dao: SongDao
    private lateinit var files: FakeMediaFileAccess
    private lateinit var journal: EditJournal
    private lateinit var writer: SafeTagWriter
    private lateinit var recovery: EditRecovery
    private lateinit var backupDir: File
    private val rescanner = FakeMediaRescanner()
    private val player = FakePlayerConnection()
    private val artworkVersions = ArtworkVersions()
    private val library = FakeLibraryRepository()
    private val engine = FakeTagEngine()

    private val probe = AudioProbe { file ->
        AudioProbeResult(mimeType = "audio/mpeg", durationMs = 180_000L, sampleSha256 = sha256(FakeTagEngine.parse(file).second))
    }

    private val songs = listOf(song(1, albumId = 10), song(2, albumId = 20), song(3, albumId = 30))
    private val titleEdit = TagEdit(mapOf(TagField.Title to FieldChange.Set("New")))

    private fun original(id: Long) =
        FakeTagEngine.encode(mapOf(TagField.Title to "Song $id"), "audio body $id".toByteArray())

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.songDao()
        files = FakeMediaFileAccess()
        for (song in songs) {
            files.songs[song.id] = original(song.id)
            files.displayNames[song.id] = song.displayName
        }
        journal = EditJournal(temp.newFolder())
        backupDir = temp.newFolder()
        writer = SafeTagWriter(engine, files, probe, journal, temp.newFolder(), backupDir)
        recovery = EditRecovery(journal, files, backupDir)
    }

    @After fun tearDown() = db.close()

    private suspend fun insertSongs() {
        dao.upsert(songs.map { songEntity(it.id, albumId = it.albumId) })
    }

    private fun TestScope.coordinator(scope: CoroutineScope = backgroundScope) = TagEditCoordinator(
        writer = writer,
        recovery = recovery,
        songDao = dao,
        files = files,
        rescanner = rescanner,
        player = player,
        artworkVersions = artworkVersions,
        library = library,
        scope = scope,
        io = UnconfinedTestDispatcher(testScheduler),
    )

    private suspend fun TagEditCoordinator.finished(): TagBatchState.Finished =
        state.first { it is TagBatchState.Finished } as TagBatchState.Finished

    private fun playing(songId: Long, index: Int) {
        player.stateFlow.value = PlayerState(
            isConnected = true,
            current = QueueItem(songId, "Song $songId", "Artist", "Album", 1, "artist", 180_000),
            currentIndex = index,
            isPlaying = true,
        )
    }

    private fun currentTitle(id: Long): String? = FakeTagEngine.parse(files.songs.getValue(id)).first[TagField.Title]

    @Test fun runsEachSongAndReportsProgress() = runTest {
        insertSongs()
        val coordinator = coordinator()
        val states = mutableListOf<TagBatchState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { coordinator.state.toList(states) }

        assertTrue(coordinator.start(songs, titleEdit))
        val finished = coordinator.finished()

        assertEquals(TagBatchState.Finished(3, emptyList()), finished)
        val progress = states.filterIsInstance<TagBatchState.Running>()
        assertTrue(progress.toString(), progress.all { it.total == 3 })
        assertEquals(listOf(0, 1, 2, 3), progress.map { it.done }.distinct())
        assertEquals(listOf(1L, 2L, 3L), player.holdRequests)
        assertEquals(listOf("New", "New", "New"), songs.map { currentTitle(it.id) })
    }

    @Test fun failureDoesNotStopBatch() = runTest {
        insertSongs()
        files.songs[2] = "not a tagged file".toByteArray()
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        val finished = coordinator.finished()

        assertEquals(2, finished.succeeded)
        assertEquals(listOf("song2.mp3"), finished.problems.map { it.displayName })
        assertEquals("New", currentTitle(1))
        assertEquals("New", currentTitle(3))
        assertEquals("Song 2", dao.getById(2)!!.title)
    }

    /** Phone bug: the app logged nothing when a write failed. */
    @Test fun failedWriteIsLoggedWithItsException() = runTest {
        insertSongs()
        engine.throwOnWrite = true
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        coordinator.finished()

        val log = ShadowLog.getLogsForTag("TagEditCoordinator").single { it.type == Log.WARN }
        assertTrue(log.msg, log.msg.contains("song 1"))
        assertTrue(log.throwable.toString(), log.throwable is TagEngineException)
    }

    @Test fun successUpdatesRoomAndRescans() = runTest {
        insertSongs()
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        coordinator.finished()

        val row = dao.getById(1)!!
        assertEquals("New", row.title)
        assertEquals("new", row.titleKey)
        assertEquals(songEntity(1, albumId = 10).copy(title = "New", titleKey = "new"), row)
        assertEquals(listOf("/storage/emulated/0/Music/song1.mp3"), rescanner.paths)
        val refresh = player.refreshes.single()
        assertEquals(listOf("New"), refresh.songs.map(Song::title))
        assertNull(refresh.hold)
    }

    @Test fun skippedCoverCountsAsEditedAndIsReported() = runTest {
        insertSongs()
        engine.coverSupported = false
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit.copy(artwork = ArtworkChange.Replace(byteArrayOf(1))))
        val finished = coordinator.finished()

        assertEquals(1, finished.succeeded)
        assertEquals(listOf(TagFileProblem("song1.mp3", "cover art not saved: this format cannot store it")), finished.problems)
        assertEquals("New", dao.getById(1)!!.title)
    }

    /** Review finding: one cover for a mixed selection skips the songs that cannot store it instead of failing them. */
    @Test fun coverOnlyBatchSkipsSongsWithoutCoverSupport() = runTest {
        insertSongs()
        files.directory = temp.newFolder()
        engine.coverUnsupportedNames += "song2.mp3"
        val coordinator = coordinator()
        val cover = byteArrayOf(1, 2, 3)

        coordinator.start(songs.take(2), TagEdit(fields = emptyMap(), artwork = ArtworkChange.Replace(cover)))
        val finished = coordinator.finished()

        assertEquals(2, finished.succeeded)
        assertEquals(listOf(TagFileProblem("song2.mp3", "cover art not saved: this format cannot store it")), finished.problems)
        assertEquals(cover.sha256Hex(), FakeTagEngine.cover(files.songs.getValue(1)))
        assertArrayEquals(original(2), files.songs.getValue(2))
        assertEquals(1, files.copyCount)
        assertEquals(1, artworkVersions.albumVersion(10))
        assertEquals(0, artworkVersions.albumVersion(20))
    }

    @Test fun renameFailureKeepsOldNameAndIsReported() = runTest {
        insertSongs()
        files.failAlways(FakeMediaFileAccess.Op.Rename)
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit.copy(fileBaseName = "renamed"))
        val finished = coordinator.finished()

        // The tags were written, so the song counts as edited; the failed rename is still reported.
        assertEquals(1, finished.succeeded)
        assertEquals(listOf("song1.mp3"), finished.problems.map { it.displayName })
        val row = dao.getById(1)!!
        assertEquals("New", row.title)
        assertEquals("song1.mp3", row.displayName)
    }

    @Test fun adjustedRenameStoresTheActualName() = runTest {
        insertSongs()
        files.adjustedName = "renamed (1).mp3"
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit.copy(fileBaseName = "renamed"))
        val finished = coordinator.finished()

        assertEquals(1, finished.succeeded)
        assertEquals(1, finished.problems.size)
        assertEquals("renamed (1).mp3", dao.getById(1)!!.displayName)
        assertEquals(listOf("/storage/emulated/0/Music/renamed (1).mp3"), rescanner.paths)
    }

    @Test fun playingSongIsHeldAndResumed() = runTest {
        insertSongs()
        playing(songId = 2, index = 1)
        player.positionMsValue = 5_000
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        coordinator.finished()

        // The held song resumes right after its own write, not after the batch; the queue is refreshed once at the end.
        val hold = EditHold(songId = 2, index = 1, positionMs = 5_000, wasPlaying = true)
        assertEquals(listOf(hold, null), player.refreshes.map { it.hold })
        assertEquals(listOf(listOf(2L), listOf(1L, 2L, 3L)), player.refreshes.map { call -> call.songs.map(Song::id) })
        assertEquals("New", player.refreshes[0].songs.single().title)
    }

    /** A paused current song is held too (the player stops it), and its hold reaches the player right after the write, to reopen it. */
    @Test fun pausedCurrentSongIsReopenedAfterItsWrite() = runTest {
        insertSongs()
        playing(songId = 2, index = 1)
        player.stateFlow.value = player.stateFlow.value.copy(isPlaying = false)
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        coordinator.finished()

        val reopen = EditHold(songId = 2, index = 1, positionMs = 0, wasPlaying = false)
        assertEquals(listOf(reopen, null), player.refreshes.map { it.hold })
    }

    @Test fun heldSongResumesBeforeTheBatchRescan() = runTest {
        insertSongs()
        playing(songId = 1, index = 0)
        rescanner.scanDone = CompletableDeferred()
        val coordinator = coordinator()

        coordinator.start(songs.take(2), titleEdit)
        rescanner.scanStarted.await()

        assertEquals(listOf(EditHold(1, 0, 0, true)), player.refreshes.map { it.hold })
        rescanner.scanDone!!.complete(Unit)
        coordinator.finished()
    }

    /** Save speed: one MediaStore scan for the whole batch, after every song is written, instead of one per song. */
    @Test fun batchIsRescannedOnceAfterTheLastWrite() = runTest {
        insertSongs()
        rescanner.scanDone = CompletableDeferred()
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        rescanner.scanStarted.await()

        assertEquals(listOf("New", "New", "New"), songs.map { currentTitle(it.id) })
        assertEquals(listOf("New", "New", "New"), songs.map { dao.getById(it.id)!!.title })
        rescanner.scanDone!!.complete(Unit)
        coordinator.finished()
        assertEquals(listOf(songs.map { "/storage/emulated/0/Music/${it.displayName}" }), rescanner.waitedScans)
    }

    @Test fun failedSongsAreNotRescanned() = runTest {
        insertSongs()
        files.songs[2] = "not a tagged file".toByteArray()
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        coordinator.finished()

        assertEquals(listOf(listOf("/storage/emulated/0/Music/song1.mp3", "/storage/emulated/0/Music/song3.mp3")), rescanner.waitedScans)
    }

    @Test fun batchWithoutWrittenSongsSkipsTheRescan() = runTest {
        insertSongs()
        engine.throwOnWrite = true
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        coordinator.finished()

        assertEquals(emptyList<List<String>>(), rescanner.waitedScans)
        assertEquals(1, library.syncRequests)
    }

    @Test fun batchRescanHasOneOverallTimeout() = runTest {
        insertSongs()
        rescanner.scanDone = CompletableDeferred()
        val coordinator = coordinator()
        val startedAt = testScheduler.currentTime

        coordinator.start(songs, TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))
        val finished = coordinator.finished()

        assertEquals(TagBatchState.Finished(3, emptyList()), finished)
        assertEquals(TagEditCoordinator.rescanTimeoutMs(3), testScheduler.currentTime - startedAt)
        assertEquals(listOf(1, 1, 1), songs.map { artworkVersions.albumVersion(it.albumId) })
    }

    @Test fun rescanTimeoutGrowsWithTheBatchUpToACap() {
        assertEquals(TagEditCoordinator.RESCAN_TIMEOUT_MS, TagEditCoordinator.rescanTimeoutMs(1))
        assertTrue(TagEditCoordinator.rescanTimeoutMs(20) > TagEditCoordinator.rescanTimeoutMs(1))
        assertEquals(TagEditCoordinator.MAX_RESCAN_TIMEOUT_MS, TagEditCoordinator.rescanTimeoutMs(MAX_SONGS_PER_EDIT))
    }

    @Test fun sharedAlbumIsBumpedOnce() = runTest {
        val sameAlbum = listOf(song(1, albumId = 10), song(2, albumId = 10))
        dao.upsert(sameAlbum.map { songEntity(it.id, albumId = it.albumId) })
        val coordinator = coordinator()

        coordinator.start(sameAlbum, TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))
        coordinator.finished()

        assertEquals(1, artworkVersions.albumVersion(10))
    }

    @Test fun failedPlayingSongIsResumed() = runTest {
        insertSongs()
        files.songs[2] = "not a tagged file".toByteArray()
        playing(songId = 2, index = 1)
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        coordinator.finished()

        val resume = player.refreshes.single { it.hold != null }
        assertEquals(EditHold(2, 1, 0, true), resume.hold)
        assertEquals(emptyList<Song>(), resume.songs)
    }

    @Test fun keptBackupIsNamedInProblem() = runTest {
        insertSongs()
        // The write-back stores wrong bytes and the restore after it fails: the backup is kept.
        files.corruptNextWriteBack = "garbage".toByteArray()
        files.failOnce(FakeMediaFileAccess.Op.WriteBack, skip = 1)
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        val problem = coordinator.finished().problems.single()

        assertEquals("song1.mp3", problem.displayName)
        val backup = journal.pending().single().backup
        assertTrue(problem.message, backup.path in problem.message)
    }

    @Test fun coverEditBumpsArtworkVersion() = runTest {
        insertSongs()
        val coordinator = coordinator()

        coordinator.start(songs.take(2), TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))
        assertEquals(2, coordinator.finished().succeeded)

        assertEquals(1, artworkVersions.albumVersion(10))
        assertEquals(1, artworkVersions.albumVersion(20))
        assertEquals(0, artworkVersions.albumVersion(30))
    }

    /** The bug: song 1 shares its album with others; only song 1's own cover version may change. */
    @Test fun coverEditBumpsTheEditedSongNotItsAlbumMates() = runTest {
        insertSongs()
        val coordinator = coordinator()

        coordinator.start(songs.take(1), TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))
        coordinator.finished()

        assertEquals(1, artworkVersions.songVersion(1))
        assertEquals(0, artworkVersions.songVersion(2))
        assertEquals(1, artworkVersions.albumVersion(10))
    }

    @Test fun titleEditBumpsNoCover() = runTest {
        insertSongs()
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        coordinator.finished()

        assertEquals(0, artworkVersions.songVersion(1))
        assertEquals(0, artworkVersions.albumVersion(10))
    }

    @Test fun coverBumpAndRefreshWaitForTheRescan() = runTest {
        insertSongs()
        val scanDone = CompletableDeferred<Unit>()
        rescanner.scanDone = scanDone
        val coordinator = coordinator()

        coordinator.start(songs.take(1), TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))
        rescanner.scanStarted.await()

        // MediaStore has not rescanned yet: a bump now would cache its old thumbnail under the new version.
        assertEquals(0, artworkVersions.albumVersion(10))
        assertEquals(emptyList<FakePlayerConnection.RefreshCall>(), player.refreshes)

        scanDone.complete(Unit)
        coordinator.finished()

        assertEquals(1, artworkVersions.albumVersion(10))
        assertEquals(1, player.refreshes.size)
    }

    /** Task 11 guarantee in a batch: no cover is bumped while any song of the batch still waits for its scan. */
    @Test fun batchCoverBumpsWaitForTheBatchRescan() = runTest {
        insertSongs()
        val scanDone = CompletableDeferred<Unit>()
        rescanner.scanDone = scanDone
        val coordinator = coordinator()

        coordinator.start(songs, TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))
        rescanner.scanStarted.await()

        assertEquals(listOf(0, 0, 0), songs.map { artworkVersions.albumVersion(it.albumId) })
        assertEquals(emptyList<FakePlayerConnection.RefreshCall>(), player.refreshes)

        scanDone.complete(Unit)
        coordinator.finished()

        assertEquals(listOf(1, 1, 1), songs.map { artworkVersions.albumVersion(it.albumId) })
        assertEquals(listOf(listOf(1L, 2L, 3L)), player.refreshes.map { call -> call.songs.map(Song::id) })
    }

    /**
     * A cancelled batch still finishes what it wrote: the bump and the queue refresh of the songs already written
     * (review Minor). The cancellation is not swallowed: the next song is never written.
     */
    @Test fun cancelledBatchStillFinishesTheSongsAlreadyWritten() = runTest {
        insertSongs()
        val job = Job()
        val coordinator = coordinator(CoroutineScope(job + UnconfinedTestDispatcher(testScheduler)))
        // Cancel during the write of song 2, after song 1 is fully written.
        files.onWriteBack = { _, songId -> if (songId == 2L) job.cancel() }

        coordinator.start(songs, TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))
        coordinator.finished()

        assertEquals(listOf(1, 0, 0), songs.map { artworkVersions.albumVersion(it.albumId) })
        assertEquals(listOf(listOf(1L)), player.refreshes.map { call -> call.songs.map(Song::id) })
        assertEquals(listOf(listOf("/storage/emulated/0/Music/song1.mp3")), rescanner.waitedScans)
        assertEquals("Song 3", currentTitle(3))
        assertTrue(job.isCancelled)
    }

    @Test fun rescanTimeoutDoesNotStopTheBatch() = runTest {
        insertSongs()
        rescanner.scanDone = CompletableDeferred()
        val coordinator = coordinator()

        coordinator.start(songs.take(1), TagEdit(emptyMap(), artwork = ArtworkChange.Replace(byteArrayOf(1, 2, 3))))

        assertEquals(TagBatchState.Finished(1, emptyList()), coordinator.finished())
        assertEquals(1, artworkVersions.albumVersion(10))
        assertEquals(1, player.refreshes.size)
    }

    @Test fun libraryUpdateFailureStillCountsAsWritten() = runTest {
        insertSongs()
        db.close()
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        val finished = coordinator.finished()

        assertEquals("New", currentTitle(1))
        assertEquals(1, finished.succeeded)
        val problem = finished.problems.single()
        assertEquals("song1.mp3", problem.displayName)
        assertTrue(problem.message, problem.message.startsWith("library not updated: "))
    }

    @Test fun moreThan500SongsAreRejected() = runTest {
        val coordinator = coordinator()
        val tooMany = (1L..501L).map { song(it) }

        assertFalse(coordinator.start(tooMany, titleEdit))
        assertEquals(TagBatchState.Idle, coordinator.state.value)
        assertTrue(coordinator.start(songs, titleEdit))
        coordinator.finished()
    }

    @Test fun tagOnlyEditKeepsArtworkVersion() = runTest {
        insertSongs()
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        coordinator.finished()

        assertEquals(0, artworkVersions.albumVersion(10))
    }

    @Test fun syncRequestedAfterBatch() = runTest {
        insertSongs()
        val coordinator = coordinator()

        coordinator.start(songs, titleEdit)
        coordinator.finished()

        assertEquals(1, library.syncRequests)
    }

    @Test fun recoveryRunsBeforeBatch() = runTest {
        insertSongs()
        // A killed process left song 1 half written, with its backup and journal entry.
        val backup = File(temp.newFolder(), "1-backup.mp3").apply { writeBytes(original(1)) }
        journal.open(1, backup, sha256(original(1)))
        files.songs[1] = "half written".toByteArray()
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        val finished = coordinator.finished()

        assertEquals(TagBatchState.Finished(1, emptyList()), finished)
        assertEquals("New", currentTitle(1))
        assertEquals(emptyList<JournalEntry>(), journal.pending())
    }

    @Test fun recoveryFailureIsReported() = runTest {
        insertSongs()
        journal.open(1, File(temp.root, "missing-backup.mp3"), "0".repeat(64))
        val coordinator = coordinator()

        coordinator.start(songs.drop(1), titleEdit)
        val finished = coordinator.finished()

        assertEquals(2, finished.succeeded)
        val problem = finished.problems.single()
        assertEquals("song1.mp3", problem.displayName)
        assertTrue(problem.message, "missing-backup.mp3" in problem.message)
    }

    /** The song of an open entry was deleted: the entry closes and its backup goes, with nothing in the summary. */
    @Test fun deletedSongOfAnEarlierEditIsNotReported() = runTest {
        insertSongs()
        val backup = File(backupDir, "9-backup.mp3").apply { writeBytes(original(1)) }
        journal.open(9, backup, sha256(original(1)))
        val coordinator = coordinator()

        coordinator.start(songs.take(1), titleEdit)
        val finished = coordinator.finished()

        assertEquals(TagBatchState.Finished(1, emptyList()), finished)
        assertEquals(emptyList<JournalEntry>(), journal.pending())
        assertFalse(backup.exists())
    }

    @Test fun secondStartWhileRunningIsRejected() = runTest {
        insertSongs()
        val coordinator = coordinator()

        assertTrue(coordinator.start(songs, titleEdit))
        assertFalse(coordinator.start(songs, titleEdit))
        coordinator.finished()

        assertTrue(coordinator.start(songs, titleEdit))
        coordinator.finished()
    }

    @Test fun dismissReturnsToIdle() = runTest {
        insertSongs()
        val coordinator = coordinator()
        coordinator.start(songs, titleEdit)
        coordinator.finished()

        coordinator.dismissSummary()

        assertEquals(TagBatchState.Idle, coordinator.state.value)
    }
}
