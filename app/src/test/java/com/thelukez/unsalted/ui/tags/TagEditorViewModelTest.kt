package com.thelukez.unsalted.ui.tags

import android.app.Application
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.artwork.ArtworkVersions
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.data.tags.AudioProbe
import com.thelukez.unsalted.data.tags.AudioProbeResult
import com.thelukez.unsalted.data.tags.CoverArtEncoder
import com.thelukez.unsalted.data.tags.EditJournal
import com.thelukez.unsalted.data.tags.EditRecovery
import com.thelukez.unsalted.data.tags.FakeMediaFileAccess
import com.thelukez.unsalted.data.tags.FakeTagEngine
import com.thelukez.unsalted.data.tags.MAX_SONGS_PER_EDIT
import com.thelukez.unsalted.data.tags.SafeTagWriter
import com.thelukez.unsalted.data.tags.TagBatchState
import com.thelukez.unsalted.data.tags.TagEditCoordinator
import com.thelukez.unsalted.data.tags.TagEngine
import com.thelukez.unsalted.data.tags.TagEngineException
import com.thelukez.unsalted.data.tags.sha256
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.AudioTags
import com.thelukez.unsalted.domain.tags.FieldChange
import com.thelukez.unsalted.domain.tags.FileNameError
import com.thelukez.unsalted.domain.tags.NumberError
import com.thelukez.unsalted.domain.tags.PICTURE_TYPE_FRONT_COVER
import com.thelukez.unsalted.domain.tags.Picture
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.domain.tags.TagSnapshot
import com.thelukez.unsalted.testing.FakeLibraryRepository
import com.thelukez.unsalted.testing.FakeMediaRescanner
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.testing.MainDispatcherRule
import com.thelukez.unsalted.testing.song
import com.thelukez.unsalted.testing.songEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TagEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val temp = TemporaryFolder()

    /** Reads tags by file name; the editor never writes, so writing is not supported. */
    private class ReadOnlyEngine(
        val tags: MutableMap<String, AudioTags> = mutableMapOf(),
        val withCover: MutableSet<String> = mutableSetOf(),
        val coverUnsupported: MutableSet<String> = mutableSetOf(),
    ) : TagEngine {
        /** Names of the files passed to [read] or [snapshot]. */
        val reads = mutableListOf<String>()

        override fun supports(file: File) = file.extension.lowercase() in setOf("mp3", "flac")
        override fun supportsCover(file: File) = file.name !in coverUnsupported
        override fun read(file: File): AudioTags {
            reads += file.name
            return tags[file.name] ?: throw TagEngineException("unreadable ${file.name}")
        }
        override fun snapshot(file: File) = reads.add(file.name).let { TagSnapshot(
            format = "fake",
            rawFields = emptyMap(),
            pictures = if (file.name in withCover) listOf(Picture(PICTURE_TYPE_FRONT_COVER, "x")) else emptyList(),
            audioSha256 = "",
        ) }
        override fun editedRawIds(before: File, after: File, edit: TagEdit) = error("not used")
        override fun write(file: File, edit: TagEdit) = error("not used")
    }

    private lateinit var db: UnsaltedDatabase
    private val library = FakeLibraryRepository()
    private val files = FakeMediaFileAccess()
    private val engine = ReadOnlyEngine()
    private val drafts = TagEditDrafts()
    private val rescanner = FakeMediaRescanner()
    private val player = FakePlayerConnection()
    private lateinit var writer: SafeTagWriter
    private lateinit var recovery: EditRecovery

    private val probe = AudioProbe { file ->
        AudioProbeResult(mimeType = "audio/mpeg", durationMs = 180_000L, sampleSha256 = sha256(FakeTagEngine.parse(file).second))
    }

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnsaltedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val journal = EditJournal(temp.newFolder())
        val backupDir = temp.newFolder()
        writer = SafeTagWriter(FakeTagEngine(), files, probe, journal, temp.newFolder(), backupDir)
        recovery = EditRecovery(journal, files, backupDir)
    }

    @After fun tearDown() = db.close()

    /** Adds [song] to the library, Room, the file access and the engine (unless its format is unsupported). */
    private suspend fun addSong(song: Song, tags: Map<TagField, String> = mapOf(TagField.Title to song.title)) {
        library.songsFlow.value += song
        db.songDao().upsert(listOf(songEntity(song.id, relativePath = song.relativePath, displayName = song.displayName)))
        files.displayNames[song.id] = song.displayName
        files.songs[song.id] = FakeTagEngine.encode(tags, "audio ${song.id}".toByteArray())
        engine.tags[song.displayName] = AudioTags(tags, trackTotal = null, discTotal = null)
    }

    private fun TestScope.coordinator() = TagEditCoordinator(
        writer = writer,
        recovery = recovery,
        songDao = db.songDao(),
        files = files,
        rescanner = rescanner,
        player = player,
        artworkVersions = ArtworkVersions(),
        library = library,
        scope = backgroundScope,
        io = UnconfinedTestDispatcher(testScheduler),
    )

    private suspend fun TestScope.viewModel(
        songIds: List<Long>,
        coordinator: TagEditCoordinator = coordinator(),
    ): TagEditorViewModel {
        val vm = TagEditorViewModel(
            draftKey = drafts.put(songIds),
            drafts = drafts,
            library = library,
            engine = engine,
            files = files,
            coverEncoder = CoverArtEncoder(ApplicationProvider.getApplicationContext<Application>().contentResolver),
            songDao = db.songDao(),
            coordinator = coordinator,
            io = main.dispatcher,
        )
        // Room runs its queries on its own threads, so wait for the state rather than only for the test scheduler.
        vm.state.first { it !is TagEditorState.Loading }
        return vm
    }

    private fun TagEditorViewModel.ready() = state.value as TagEditorState.Ready

    @Test fun singleSongPrefillsFromFile() = runTest {
        addSong(song(1, displayName = "Intro.mp3"), mapOf(TagField.Title to "Intro", TagField.Year to "2001"))
        engine.withCover += "Intro.mp3"

        val ready = viewModel(listOf(1)).ready()

        assertEquals("Intro", ready.fields.getValue(TagField.Title).text)
        assertEquals("2001", ready.fields.getValue(TagField.Year).text)
        assertEquals("", ready.fields.getValue(TagField.Genre).text)
        assertFalse(ready.fields.getValue(TagField.Title).multipleValues)
        assertEquals("Intro", ready.fileBaseName)
        assertEquals("mp3", ready.fileExtension)
        assertTrue(ready.hasExistingCover)
        assertEquals(ArtworkChange.Keep, ready.cover)
        assertEquals(1, ready.songCount)
        assertEquals(0, ready.unsupportedCount)
    }

    /** The preview shows the first song's own cover, not its album's (which MediaStore takes from another song). */
    @Test fun coverPreviewIsTheFirstSongsOwnCover() = runTest {
        addSong(song(5, albumId = 9), mapOf(TagField.Title to "Five"))
        addSong(song(6, albumId = 9), mapOf(TagField.Title to "Six"))

        assertEquals(5L, viewModel(listOf(5, 6)).ready().previewSongId)
    }

    @Test fun multiSelectShowsMultipleValues() = runTest {
        addSong(song(1), mapOf(TagField.Title to "One", TagField.Album to "Same"))
        addSong(song(2), mapOf(TagField.Title to "Two", TagField.Album to "Same"))

        val ready = viewModel(listOf(1, 2)).ready()

        assertTrue(ready.fields.getValue(TagField.Title).multipleValues)
        assertEquals("", ready.fields.getValue(TagField.Title).text)
        assertFalse(ready.fields.getValue(TagField.Album).multipleValues)
        assertEquals("Same", ready.fields.getValue(TagField.Album).text)
        assertNull("no file name field for several songs", ready.fileBaseName)
        assertFalse(ready.hasExistingCover)
        assertEquals(2, ready.songCount)
    }

    /** Phone bug: a WAV INFO file was offered a cover change it cannot store. */
    @Test fun singleSongWithoutCoverSupportCannotChangeCover() = runTest {
        addSong(song(1, displayName = "a.mp3"))
        engine.coverUnsupported += "a.mp3"
        engine.withCover += "a.mp3"
        val vm = viewModel(listOf(1))

        assertEquals(1, vm.ready().coverUnsupportedCount)
        assertFalse(vm.ready().canEditCover)
        vm.onRemoveCover()
        assertEquals(ArtworkChange.Keep, vm.ready().cover)
    }

    @Test fun mixedSelectionCanChangeCoverAndCountsTheRest() = runTest {
        addSong(song(1))
        addSong(song(2))
        engine.coverUnsupported += "song2.mp3"
        engine.withCover += "song1.mp3"
        val vm = viewModel(listOf(1, 2))

        assertEquals(1, vm.ready().coverUnsupportedCount)
        assertTrue(vm.ready().canEditCover)
        vm.onRemoveCover()
        assertEquals(ArtworkChange.Remove, vm.ready().cover)
    }

    @Test fun invalidYearBlocksSave() = runTest {
        addSong(song(1))
        val vm = viewModel(listOf(1))

        vm.onFieldChange(TagField.Year, "20x1")

        assertNull(vm.saveRequest())
        assertEquals(NumberError.NotANumber, vm.ready().numberErrors[TagField.Year])
        vm.onFieldChange(TagField.Year, "2001")
        assertTrue(vm.ready().numberErrors.isEmpty())
        assertNotNull(vm.saveRequest())
    }

    @Test fun duplicateFileNameBlocksSave() = runTest {
        addSong(song(1, displayName = "a.mp3"))
        db.songDao().upsert(listOf(songEntity(2, displayName = "B.mp3")))
        val vm = viewModel(listOf(1))

        vm.onFileNameChange("  b  ")

        assertNull(vm.saveRequest())
        assertEquals(FileNameError.Exists, vm.ready().fileNameError)
        vm.onFileNameChange("  c  ")
        assertEquals("trimmed before building the edit", "c", vm.saveRequest()?.edit?.fileBaseName)
    }

    @Test fun deniedWriteRequestStartsNothing() = runTest {
        addSong(song(1))
        val coordinator = coordinator()
        val vm = viewModel(listOf(1), coordinator)
        vm.onFieldChange(TagField.Title, "New")
        assertNotNull(vm.saveRequest())

        vm.onWriteResult(granted = false)
        advanceUntilIdle()

        assertEquals(TagBatchState.Idle, coordinator.state.value)
        assertTrue(player.holdRequests.isEmpty())
        assertNull(vm.message.value)
    }

    @Test fun grantedStartsCoordinatorWithSupportedSongsOnly() = runTest {
        addSong(song(1))
        addSong(song(2, displayName = "song2.flac"))
        addSong(song(3, displayName = "song3.ogg"))
        val coordinator = coordinator()
        val vm = viewModel(listOf(1, 2, 3), coordinator)
        assertEquals(1, vm.ready().unsupportedCount)
        assertEquals(2, vm.ready().songCount)

        vm.onFieldChange(TagField.Genre, "Rock")
        val request = vm.saveRequest()!!
        vm.onWriteResult(granted = true)
        coordinator.state.first { it is TagBatchState.Finished }

        assertEquals(2, request.uris.size)
        assertEquals(FieldChange.Set("Rock"), request.edit.fields[TagField.Genre])
        assertEquals(listOf(1L, 2L), player.holdRequests)
        assertEquals("editor closes", Unit, withTimeoutOrNull(1_000) { vm.closed.first() })
    }

    @Test fun grantedWhileRunningKeepsEditorOpen() = runTest {
        addSong(song(1))
        addSong(song(2))
        val coordinator = coordinator()
        val vm = viewModel(listOf(1), coordinator)
        vm.onFieldChange(TagField.Title, "New")
        assertNotNull(vm.saveRequest())
        // Another batch starts (from elsewhere) while the system dialog is open, and waits on its rescan.
        rescanner.scanDone = CompletableDeferred()
        assertTrue(coordinator.start(listOf(song(2)), TagEdit(mapOf(TagField.Title to FieldChange.Set("Busy")))))
        vm.isBatchRunning.first { it }

        vm.onWriteResult(granted = true)
        advanceUntilIdle()

        assertEquals(TagEditorMessage.BatchRunning, vm.message.value)
        assertTrue(vm.state.value is TagEditorState.Ready)
        assertFalse(1L in player.holdRequests)
    }

    @Test fun coverRemovalOnManyAsksFirst() = runTest {
        addSong(song(1))
        addSong(song(2))
        engine.withCover += "song2.mp3"
        val vm = viewModel(listOf(1, 2))
        assertTrue(vm.ready().hasExistingCover)

        vm.onRemoveCover()

        assertNull(vm.saveRequest())
        assertEquals(SaveConfirmation(songCount = 2, cover = ArtworkChange.Remove, clearedFields = emptyList()), vm.confirmation.value)
        val request = vm.confirmSave()
        assertNull(vm.confirmation.value)
        assertEquals(ArtworkChange.Remove, request?.edit?.artwork)
        assertEquals(2, request?.uris?.size)
    }

    @Test fun overLimitSelectionIsRefusedBeforeReading() = runTest {
        val ids = (1L..MAX_SONGS_PER_EDIT + 1L).toList()
        library.songsFlow.value = ids.map { song(it) }
        for (id in ids) {
            files.displayNames[id] = "song$id.mp3"
            engine.tags["song$id.mp3"] = AudioTags(mapOf(TagField.Title to "Song $id"), trackTotal = null, discTotal = null)
        }

        val vm = viewModel(ids)

        assertEquals(TagEditorMessage.TooManySongs, vm.message.value)
        assertEquals(TagEditorState.Missing, vm.state.value)
        assertNull(vm.saveRequest())
        assertTrue("no file read", engine.reads.isEmpty())
    }

    @Test fun removeWithoutExistingCoverKeepsCover() = runTest {
        addSong(song(1))
        addSong(song(2))
        val vm = viewModel(listOf(1, 2))
        assertFalse(vm.ready().hasExistingCover)

        vm.onRemoveCover()

        assertEquals(ArtworkChange.Keep, vm.ready().cover)
    }

    @Test fun emptyEditReturnsNoRequest() = runTest {
        addSong(song(1))
        val vm = viewModel(listOf(1))
        vm.onFieldChange(TagField.Title, "Song 1")
        vm.onFileNameChange("song1")

        assertNull(vm.saveRequest())
        advanceUntilIdle()

        assertNull(vm.confirmation.value)
        assertEquals("editor closes", Unit, withTimeoutOrNull(1_000) { vm.closed.first() })
    }

    @Test fun missingDraftShowsMissing() = runTest {
        val vm = TagEditorViewModel(
            draftKey = 12345L,
            drafts = drafts,
            library = library,
            engine = engine,
            files = files,
            coverEncoder = CoverArtEncoder(ApplicationProvider.getApplicationContext<Application>().contentResolver),
            songDao = db.songDao(),
            coordinator = coordinator(),
            io = main.dispatcher,
        )
        advanceUntilIdle()

        assertEquals(TagEditorState.Missing, vm.state.value)
    }
}
