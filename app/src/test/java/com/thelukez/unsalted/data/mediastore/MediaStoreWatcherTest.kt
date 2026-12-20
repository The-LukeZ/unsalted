package com.thelukez.unsalted.data.mediastore

import android.content.Context
import android.provider.MediaStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.db.UnsaltedDatabase
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.testing.FakeMediaRescanner
import com.thelukez.unsalted.testing.FakeMediaStoreSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.io.File

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class MediaStoreWatcherTest {
    @get:Rule val tmp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UnsaltedDatabase
    private val source = FakeMediaStoreSource()
    private lateinit var syncer: LibrarySyncer

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UnsaltedDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    private fun TestScope.watcher(): MediaStoreWatcher {
        val file = File(tmp.root, "settings.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        syncer = LibrarySyncer(
            source, db.songDao(), SettingsRepository(dataStore), FakeMediaRescanner(), SyncStateStore(dataStore),
            StandardTestDispatcher(testScheduler),
        )
        return MediaStoreWatcher(context, syncer, backgroundScope)
    }

    private fun notifyMediaStoreChanged() {
        // A descendant URI, as MediaStore sends for a single changed file.
        context.contentResolver.notifyChange(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI.buildUpon().appendPath("42").build(),
            null,
        )
        ShadowLooper.idleMainLooper()
    }

    @Test fun mediaStoreChangeTriggersOneDebouncedSync() = runTest {
        watcher().start()
        runCurrent()
        repeat(3) { notifyMediaStoreChanged() }
        advanceTimeBy(500)
        runCurrent()
        assertEquals(0, source.fullQueries)
        advanceTimeBy(600)
        runCurrent()
        // The sync reads Room (a thread hop) before it queries MediaStore: wait for it, then count.
        awaitSyncFinished()
        assertEquals(1, source.fullQueries)
    }

    @Test fun startingTwiceRegistersOnlyOneObserver() = runTest {
        val watcher = watcher()
        watcher.start()
        watcher.start()
        runCurrent()
        notifyMediaStoreChanged()
        advanceTimeBy(1_100)
        runCurrent()
        // Two registered observers would each run a sync.
        awaitSyncFinished()
        assertEquals(1, source.fullQueries)
    }

    /** Room runs the sync's writes on its own thread; closing the database under them leaks a connection. */
    private suspend fun awaitSyncFinished() {
        syncer.isSyncing.first { !it }
    }
}
