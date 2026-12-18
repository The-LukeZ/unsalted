package com.thelukez.unsalted.playback

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.repository.RestorableQueue
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SavedQueue
import com.thelukez.unsalted.domain.playback.SavedQueueItem
import com.thelukez.unsalted.testing.FakePlaybackStateRepository
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import kotlin.random.Random

/**
 * Restorer and persister wired as in PlaybackService: a Bluetooth resumption is answered before the start
 * restore runs (so that one is skipped), the persister starts on the empty player, and Media3 never sets the
 * answered items. The watchdog must undo the resumption without deleting the saved queue.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DroppedResumeInServiceOrderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scheduler = TestCoroutineScheduler()
    private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler))
    private val repo = FakePlaybackStateRepository()
    private val songs = (10L until 13L).map { song(it) }
    private val saved = RestorableQueue(
        queue = SavedQueue(
            items = songs.map { SavedQueueItem(it.id, userQueued = false) },
            shuffleOrder = listOf(1, 2, 0),
            currentIndex = 1,
            positionMs = 5_000,
            playMode = PlayMode(shuffle = true, repeat = RepeatMode.All),
        ),
        songs = songs,
    )
    private lateinit var exo: ExoPlayer
    private lateinit var player: ShufflingPlayer
    private lateinit var persister: QueuePersister

    @Before fun setUp() {
        exo = TestExoPlayerBuilder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build()
        player = ShufflingPlayer(exo, Random(5))
        persister = QueuePersister(exo, repo, scope, scope)
        repo.loadResult = saved
    }

    @After fun tearDown() {
        persister.release()
        player.release()
    }

    private fun advance(ms: Long = 0) {
        scheduler.runCurrent()
        scheduler.advanceTimeBy(ms)
        scheduler.runCurrent()
        ShadowLooper.idleMainLooper()
    }

    @Test fun droppedResumeKeepsSavedQueueAndRunsTheStartRestoreAgain() {
        val restorer = PlaybackRestorer(repo, scope)
        val first = restorer.resumption(player, isForPlayback = true)
        scope.launch {
            try {
                restorer.restoreInto(player)
            } finally {
                persister.start()
            }
        }
        advance()
        assertTrue(first.isDone)
        // The start restore was skipped for the answered resumption; Media3 never applies it.
        assertEquals(0, player.mediaItemCount)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)

        advance(10_000)
        advance(2_000)

        assertEquals(0, repo.clears)
        assertEquals(3, player.mediaItemCount)
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertTrue(player.shuffleModeEnabled)
        // A second Bluetooth press still finds the saved queue.
        val second = restorer.resumption(player, isForPlayback = true)
        advance()
        assertEquals(3, second.get().mediaItems.size)
    }
}
