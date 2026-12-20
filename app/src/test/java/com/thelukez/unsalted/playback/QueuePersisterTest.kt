package com.thelukez.unsalted.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SavedQueueItem
import com.thelukez.unsalted.domain.playback.playOrder
import com.thelukez.unsalted.testing.FakePlaybackStateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/**
 * The player runs on the Robolectric main looper with a fake clock; both coroutine scopes share one test
 * scheduler. Coroutine time (debounce, ticker) moves only through [advance]; the looper is drained with
 * [ShadowLooper.idleMainLooper] so player events reach the persister. Playback itself never runs on, so
 * `isPlaying` stays true until the test pauses.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class QueuePersisterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val repo = FakePlaybackStateRepository()
    private lateinit var player: ExoPlayer
    private lateinit var persister: QueuePersister

    @Before fun setUp() {
        player = TestExoPlayerBuilder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build()
        persister = QueuePersister(player, repo, CoroutineScope(dispatcher), CoroutineScope(dispatcher))
    }

    @After fun tearDown() {
        persister.release()
        player.release()
    }

    private fun lib(id: Long): MediaItem = MediaItem.Builder().setMediaId(id.toString()).setUri("file:///m/$id").build()

    private fun other(name: String): MediaItem = MediaItem.Builder().setMediaId(name).setUri("file:///m/$name").build()

    /** Runs the player until every command so far is handled and its events are delivered. */
    private fun drainPlayer() {
        TestPlayerRunHelper.runUntilPendingCommandsAreFullyHandled(player)
        ShadowLooper.idleMainLooper()
    }

    /** Starts what was launched, moves coroutine time by [ms], then runs what is due. */
    private fun advance(ms: Long = 0) {
        scheduler.runCurrent()
        scheduler.advanceTimeBy(ms)
        scheduler.runCurrent()
    }

    /** Lets earlier player events arrive first, as the restore does before the service calls start. */
    private fun startPersister() {
        drainPlayer()
        persister.start()
    }

    private fun startPlayback() {
        player.prepare()
        player.play()
        TestPlayerRunHelper.runUntilPlaybackState(player, Player.STATE_READY)
        drainPlayer()
    }

    // --- snapshot ---

    @Test fun snapshotKeepsOrderFlagsAndShuffle() {
        player.shuffleModeEnabled = true
        player.repeatMode = Player.REPEAT_MODE_ALL
        player.setMediaItems(listOf(lib(10), lib(11).asUserQueueItem(), lib(12), lib(13)), 2, 1_500)
        val timeline = player.currentTimeline
        val expectedOrder = playOrder(timeline.getFirstWindowIndex(true)) {
            timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true)
        }

        val snapshot = player.toSavedQueue()!!

        assertEquals(
            listOf(
                SavedQueueItem(10, false),
                SavedQueueItem(11, true),
                SavedQueueItem(12, false),
                SavedQueueItem(13, false),
            ),
            snapshot.items,
        )
        assertEquals(expectedOrder, snapshot.shuffleOrder)
        assertEquals(listOf(0, 1, 2, 3), snapshot.shuffleOrder.sorted())
        assertEquals(2, snapshot.currentIndex)
        assertEquals(1_500L, snapshot.positionMs)
        assertEquals(PlayMode(true, RepeatMode.All), snapshot.playMode)
    }

    @Test fun snapshotWithShuffleOffHasNoShuffleOrder() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        assertEquals(emptyList<Int>(), player.toSavedQueue()!!.shuffleOrder)
    }

    @Test fun snapshotDropsNonLibraryItems() {
        player.shuffleModeEnabled = true
        player.setMediaItems(listOf(lib(10), other("abc"), lib(12), other("def")), 2, 0)

        val snapshot = player.toSavedQueue()!!

        assertEquals(listOf(10L, 12L), snapshot.items.map { it.songId })
        assertEquals(1, snapshot.currentIndex)
        assertEquals(listOf(0, 1), snapshot.shuffleOrder.sorted())
    }

    @Test fun snapshotOfEmptyPlayerIsNull() {
        assertNull(player.toSavedQueue())
    }

    @Test fun snapshotOfOnlyNonLibraryItemsIsNull() {
        player.setMediaItems(listOf(other("abc")), 0, 0)
        assertNull(player.toSavedQueue())
    }

    // --- start ---

    @Test fun eventsBeforeStartAreIgnored() {
        player.setMediaItems(listOf(lib(10)), 0, 0)
        player.repeatMode = Player.REPEAT_MODE_ONE
        drainPlayer()
        advance(30_000)

        assertEquals(0, repo.saved.size)
        assertEquals(0, repo.clears)
        assertEquals(0, repo.positions.size)
    }

    @Test fun startOnAnEmptyPlayerWritesNothing() {
        startPersister()
        advance(30_000)

        assertEquals(0, repo.saved.size)
        assertEquals(0, repo.clears)
    }

    @Test fun startSavesNonEmptyPlayerAndStartsTicker() {
        player.setMediaItems(listOf(lib(10), lib(11)), 1, 0)
        startPlayback()

        startPersister()
        advance()

        assertEquals(1, repo.saved.size)
        assertEquals(listOf(10L, 11L), repo.saved.single().items.map { it.songId })
        assertEquals(1, repo.saved.single().currentIndex)
        assertEquals(0, repo.positions.size)

        advance(10_000)

        assertEquals(1, repo.positions.size)
        assertEquals(1, repo.positions.single().first)
    }

    // --- queue writes ---

    @Test fun queueChangeSavedOnceAfterDebounce() {
        startPersister()
        player.addMediaItem(lib(10))
        drainPlayer()
        advance(400)
        player.addMediaItem(lib(11))
        drainPlayer()
        advance(400)
        player.addMediaItem(lib(12))
        drainPlayer()
        advance(900)
        assertEquals(0, repo.saved.size)

        advance(100)

        assertEquals(1, repo.saved.size)
        assertEquals(listOf(10L, 11L, 12L), repo.saved.single().items.map { it.songId })
    }

    @Test fun shuffleAndRepeatChangesAreSavedWithTheQueue() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        startPersister()
        advance()
        player.shuffleModeEnabled = true
        player.repeatMode = Player.REPEAT_MODE_ALL
        drainPlayer()
        advance(1_000)

        assertEquals(2, repo.saved.size)
        assertEquals(PlayMode(true, RepeatMode.All), repo.saved.last().playMode)
        assertEquals(listOf(0, 1), repo.saved.last().shuffleOrder.sorted())
    }

    @Test fun anIdenticalSnapshotWritesNothing() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        startPersister()
        advance()
        player.addMediaItem(lib(12))
        player.removeMediaItem(2)
        drainPlayer()
        advance(1_000)

        assertEquals(1, repo.saved.size)
        assertEquals(0, repo.positions.size)
    }

    @Test fun nextItemWritesPositionOnlyAndDoesNotRewriteQueue() {
        player.setMediaItems(listOf(lib(10), lib(11), lib(12)), 0, 0)
        startPersister()
        advance()
        assertEquals(1, repo.saved.size)

        player.seekToNextMediaItem()
        drainPlayer()
        advance(2_000)

        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(1, repo.saved.size)
        assertEquals(1, repo.positions.size)
        assertEquals(1, repo.positions.single().first)
    }

    @Test fun autoAdvanceDoesNotRewriteQueue() {
        player.setMediaItems(listOf(lib(10), lib(11), lib(12)), 0, 0)
        startPlayback()
        startPersister()
        advance()
        assertEquals(1, repo.saved.size)

        TestPlayerRunHelper.runUntilPositionDiscontinuity(player, Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
        drainPlayer()
        advance(2_000)

        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(1, repo.saved.size)
        assertEquals(1, repo.positions.last().first)
        assertEquals(setOf(0, 1), repo.positions.map { it.first }.toSet())
    }

    @Test fun emptyQueueClears() {
        player.setMediaItems(listOf(lib(10)), 0, 0)
        startPersister()
        advance()
        player.clearMediaItems()
        drainPlayer()
        advance(1_000)

        assertEquals(1, repo.saved.size)
        assertEquals(1, repo.clears)

        player.clearMediaItems()
        player.addMediaItem(lib(11))
        player.clearMediaItems()
        drainPlayer()
        advance(1_000)

        assertEquals(1, repo.clears)
    }

    @Test fun queueClearSavesImmediately() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        startPersister()
        advance()
        assertEquals(1, repo.saved.size)

        player.clearMediaItems()
        drainPlayer()
        advance()

        assertEquals(1, repo.clears)
    }

    @Test fun releaseFlushesPendingQueueWrite() {
        startPersister()
        player.setMediaItems(listOf(lib(10), lib(11)), 1, 0)
        drainPlayer()
        advance(200)
        assertEquals(0, repo.saved.size)

        persister.release()
        advance()

        assertEquals(1, repo.saved.size)
        assertEquals(1, repo.saved.single().currentIndex)
    }

    @Test fun releaseWritesTheCurrentPosition() {
        player.setMediaItems(listOf(lib(10), lib(11)), 1, 2_000)
        startPersister()
        advance()
        persister.release()
        advance()

        assertEquals(listOf(1 to 2_000L), repo.positions)
    }

    @Test fun nothingIsWrittenAfterRelease() {
        player.setMediaItems(listOf(lib(10)), 0, 0)
        startPersister()
        advance()
        persister.release()
        advance()
        val saved = repo.saved.size
        val positions = repo.positions.size

        player.addMediaItem(lib(11))
        drainPlayer()
        advance(30_000)

        assertEquals(saved, repo.saved.size)
        assertEquals(positions, repo.positions.size)
    }

    // --- position writes ---

    @Test fun pauseSavesPositionOnly() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        startPlayback()
        startPersister()
        advance()

        player.pause()
        drainPlayer()
        advance()

        assertEquals(1, repo.saved.size)
        assertEquals(1, repo.positions.size)
        assertEquals(0, repo.positions.single().first)
    }

    @Test fun seekSavesPosition() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        player.prepare()
        TestPlayerRunHelper.runUntilPlaybackState(player, Player.STATE_READY)
        startPersister()
        advance()

        player.seekTo(0, 4_000)
        drainPlayer()
        advance()

        assertEquals(listOf(0 to 4_000L), repo.positions)
        assertEquals(1, repo.saved.size)
    }

    @Test fun positionIndexCountsLibraryItemsOnly() {
        player.setMediaItems(listOf(other("abc"), lib(10), other("def"), lib(11)), 3, 0)
        startPlayback()
        startPersister()
        advance()

        player.pause()
        drainPlayer()
        advance()

        assertEquals(1, repo.positions.size)
        assertEquals(1, repo.positions.single().first)
        assertEquals(1, repo.saved.single().currentIndex)
    }

    @Test fun noPositionIsWrittenWhileTheCurrentItemIsNotALibrarySong() {
        player.setMediaItems(listOf(other("abc"), lib(10)), 0, 0)
        startPlayback()
        startPersister()
        advance()

        player.pause()
        drainPlayer()
        advance(30_000)

        assertNotNull(repo.saved.singleOrNull())
        assertEquals(0, repo.positions.size)
    }

    @Test fun playingSavesPositionEvery10s() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        startPlayback()
        startPersister()
        advance()

        advance(10_000)
        assertEquals(1, repo.positions.size)
        // Coroutine time does not move the player's clock: play on for a second so the next tick sees a new
        // position (an unchanged position is deduped).
        TestPlayerRunHelper.advance(player).untilPositionAtLeast(player.currentPosition + 1_000)
        advance(10_000)

        assertEquals(2, repo.positions.size)
        assertNotEquals(repo.positions[0], repo.positions[1])
    }

    @Test fun noPositionIsWrittenWhileAQueueSaveIsPending() {
        player.setMediaItems(listOf(lib(10), lib(11), lib(12)), 0, 0)
        startPlayback()
        startPersister()
        advance()
        assertEquals(1, repo.saved.size)

        // A different queue whose new current index (1) is also valid in the old one.
        player.setMediaItems(listOf(lib(20), lib(21), lib(22), lib(23)), 1, 3_000)
        drainPlayer()
        advance(500)

        assertEquals(0, repo.positions.size)
        assertEquals(1, repo.saved.size)

        advance(500)

        assertEquals(0, repo.positions.size)
        assertEquals(2, repo.saved.size)
        assertEquals(listOf(20L, 21L, 22L, 23L), repo.saved.last().items.map { it.songId })
        assertEquals(1, repo.saved.last().currentIndex)
    }

    @Test fun pausedDoesNoPeriodicWrites() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        startPersister()
        advance()

        advance(60_000)

        assertEquals(0, repo.positions.size)
    }

    @Test fun theTickerStopsWhenPlaybackPauses() {
        player.setMediaItems(listOf(lib(10), lib(11)), 0, 0)
        startPlayback()
        startPersister()
        advance()
        player.pause()
        drainPlayer()
        advance()
        val afterPause = repo.positions.size

        advance(60_000)

        assertEquals(afterPause, repo.positions.size)
    }
}
