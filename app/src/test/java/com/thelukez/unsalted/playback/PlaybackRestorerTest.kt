package com.thelukez.unsalted.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.repository.RestorableQueue
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SavedQueue
import com.thelukez.unsalted.domain.playback.SavedQueueItem
import com.thelukez.unsalted.domain.playback.playOrder
import com.thelukez.unsalted.testing.FakePlaybackStateRepository
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.ExecutionException
import kotlin.random.Random

/**
 * The restorer runs on an unconfined supervisor scope, so the load and the futures complete inside the call
 * on the test (main) thread, as they would on the service's main scope.
 */
@RunWith(RobolectricTestRunner::class)
class PlaybackRestorerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = FakePlaybackStateRepository()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private lateinit var player: ShufflingPlayer
    private lateinit var restorer: PlaybackRestorer

    /** Current item 0 sits third in the play order, so a reshuffle (current first) would change it. */
    private val savedOrder = listOf(3, 5, 0, 4, 1, 2)
    private val songs = (10L until 16L).map { song(it) }
    private val saved = RestorableQueue(
        queue = SavedQueue(
            items = songs.mapIndexed { i, s -> SavedQueueItem(s.id, userQueued = i == 4 || i == 1) },
            shuffleOrder = savedOrder,
            currentIndex = 0,
            positionMs = 42_000,
            playMode = PlayMode(shuffle = true, repeat = RepeatMode.All),
        ),
        songs = songs,
    )

    @Before fun setUp() {
        player = ShufflingPlayer(
            TestExoPlayerBuilder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build(),
            Random(5),
        )
        restorer = PlaybackRestorer(repo, scope)
    }

    @After fun tearDown() = player.release()

    private fun restore() = runBlocking { restorer.restoreInto(player) }

    private fun fullOrder(): List<Int> {
        val timeline = player.currentTimeline
        return playOrder(timeline.getFirstWindowIndex(true)) {
            timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true)
        }
    }

    private fun applyResumption(isForPlayback: Boolean): MediaSession.MediaItemsWithStartPosition {
        val result = restorer.resumption(player, isForPlayback).get()
        player.setMediaItems(result.mediaItems, result.startIndex, result.startPositionMs)
        return result
    }

    @Test fun restoreKeepsExactShuffleOrder() {
        repo.loadResult = saved
        restore()
        ShadowLooper.idleMainLooper()
        assertEquals(savedOrder, fullOrder())
        assertEquals(songs.map { it.id.toString() }, List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId })
    }

    @Test fun restoreLeavesPlayerIdleAtSavedPosition() {
        repo.loadResult = saved
        restore()
        ShadowLooper.idleMainLooper()
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertFalse(player.playWhenReady)
        assertEquals(0, player.currentMediaItemIndex)
        assertEquals(42_000L, player.currentPosition)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertTrue(player.shuffleModeEnabled)
    }

    @Test fun restoreSkippedWhenPlayerHasItems() {
        repo.loadResult = saved
        val existing = MediaItem.Builder().setMediaId("99").setUri("file:///m/99").build()
        player.setMediaItems(listOf(existing), 0, 0)
        restore()
        assertEquals(1, player.mediaItemCount)
        assertEquals("99", player.getMediaItemAt(0).mediaId)
        assertFalse(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)
    }

    @Test fun restoreWithNothingSavedLeavesPlayerEmpty() {
        restore()
        assertEquals(0, player.mediaItemCount)
        assertFalse(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)
    }

    @Test fun resumptionWithNothingSavedFails() {
        val future = restorer.resumption(player, isForPlayback = true)
        val error = assertThrows(ExecutionException::class.java) { future.get() }
        assertTrue(error.cause is UnsupportedOperationException)
        assertEquals(0, player.mediaItemCount)
    }

    @Test fun resumptionItemsKeepOrderThroughSetMediaItems() {
        repo.loadResult = saved
        val result = applyResumption(isForPlayback = true)
        ShadowLooper.idleMainLooper()
        assertEquals(6, result.mediaItems.size)
        assertEquals(0, result.startIndex)
        assertEquals(42_000L, result.startPositionMs)
        assertEquals(savedOrder, fullOrder())
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertTrue(player.shuffleModeEnabled)
    }

    @Test fun resumptionForMetadataOnlyDoesNotArmOrder() {
        repo.loadResult = saved
        val result = restorer.resumption(player, isForPlayback = false).get()
        assertEquals(listOf("10"), result.mediaItems.map { it.mediaId })
        assertEquals(0, result.startIndex)
        assertEquals(42_000L, result.startPositionMs)
        assertEquals(0, player.mediaItemCount)
        assertFalse(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)

        // A later set with the same items reshuffles as usual: current item first.
        player.shuffleModeEnabled = true
        player.setMediaItems(saved.toMediaItems(), 0, 0)
        assertEquals(0, fullOrder().first())
    }

    @Test fun resumptionBeforeRestoreKeepsOrder() {
        repo.loadResult = saved
        applyResumption(isForPlayback = true)
        restore()
        ShadowLooper.idleMainLooper()
        assertEquals(6, player.mediaItemCount)
        assertEquals(savedOrder, fullOrder())
        assertEquals(1, repo.loads)
    }

    @Test fun laterResumptionAfterClearFails() {
        repo.loadResult = saved
        restore()
        // The user removed every item; the persister cleared the save.
        player.clearMediaItems()
        repo.loadResult = null
        val error = assertThrows(ExecutionException::class.java) {
            restorer.resumption(player, isForPlayback = true).get()
        }
        assertTrue(error.cause is UnsupportedOperationException)
        assertEquals(0, player.mediaItemCount)
        assertEquals(2, repo.loads)
    }

    @Test fun laterResumptionReturnsTheQueueSavedNow() {
        repo.loadResult = saved
        restore()
        player.clearMediaItems()
        val newSongs = (20L until 23L).map { song(it) }
        repo.loadResult = RestorableQueue(
            queue = SavedQueue(
                items = newSongs.map { SavedQueueItem(it.id, userQueued = false) },
                shuffleOrder = emptyList(),
                currentIndex = 2,
                positionMs = 5_000,
                playMode = PlayMode(shuffle = false, repeat = RepeatMode.One),
            ),
            songs = newSongs,
        )
        val result = applyResumption(isForPlayback = true)
        assertEquals(listOf("20", "21", "22"), result.mediaItems.map { it.mediaId })
        assertEquals(2, result.startIndex)
        assertEquals(5_000L, result.startPositionMs)
        assertFalse(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
        assertEquals(2, player.currentMediaItemIndex)
    }

    @Test fun laterResumptionWithFailedLoadFails() {
        repo.loadResult = saved
        restore()
        player.clearMediaItems()
        repo.loadError = IllegalStateException("database broken")
        val error = assertThrows(ExecutionException::class.java) {
            restorer.resumption(player, isForPlayback = true).get()
        }
        assertTrue(error.cause is UnsupportedOperationException)
    }

    @Test fun restoreSkippedWhileAnsweredResumptionIsNotAppliedYet() {
        repo.loadResult = saved
        // Media3 applies the answer later, on its own handler; the restore in between must not fill the player.
        val result = restorer.resumption(player, isForPlayback = true).get()
        restore()
        assertEquals(0, player.mediaItemCount)
        player.setMediaItems(result.mediaItems, result.startIndex, result.startPositionMs)
        ShadowLooper.idleMainLooper()
        assertEquals(savedOrder, fullOrder())
    }

    @Test fun droppedBluetoothResumeRestoresPlayMode() {
        repo.loadResult = saved
        // Media3 got the answer but never applies it: the shuffle and repeat set for it must go back.
        restorer.resumption(player, isForPlayback = true).get()
        assertTrue(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)

        val shuffleChanges = mutableListOf<Boolean>()
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                shuffleChanges += shuffleModeEnabled
            }
        })

        restorer.abortPendingResumption(player)
        ShadowLooper.idleMainLooper()

        // The previous mode went back first, then the start restore (no longer skipped) set the saved one.
        assertEquals(listOf(false, true), shuffleChanges)
        assertEquals(6, player.mediaItemCount)
        assertEquals(savedOrder, fullOrder())
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
    }

    @Test fun appliedResumptionCannotBeAborted() {
        repo.loadResult = saved
        applyResumption(isForPlayback = true)
        ShadowLooper.idleMainLooper()

        restorer.abortPendingResumption(player)

        assertTrue(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertEquals(savedOrder, fullOrder())
    }

    @Test fun failedLoadDoesNotThrowFromRestore() {
        repo.loadError = IllegalStateException("database broken")
        restore()
        assertEquals(0, player.mediaItemCount)
    }

    @Test fun userQueueFlagsSurviveRestore() {
        repo.loadResult = saved
        restore()
        val flagged = (0 until player.mediaItemCount).filter { player.getMediaItemAt(it).isUserQueueItem }
        assertEquals(listOf(1, 4), flagged)
    }
}
