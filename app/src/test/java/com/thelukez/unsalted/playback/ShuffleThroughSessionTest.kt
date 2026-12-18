package com.thelukez.unsalted.playback

import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.SessionResult
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.random.Random

/**
 * The app's real path: a controller sends commands, the session applies them to the [ShufflingPlayer].
 * Guards the play order the queue screen shows and Next walks (current first, user queue next).
 */
@RunWith(RobolectricTestRunner::class)
class ShuffleThroughSessionTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val songs = (0L until 8L).map { song(it + 10) }
    private lateinit var player: ShufflingPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var controller: MediaController

    private class NoopTarget : SleepTimerTarget {
        override var volume = 1f
        override var pauseAtEndOfMediaItems = false
        override fun pause() = Unit
    }

    @Before fun setUp() {
        player = ShufflingPlayer(
            ExoPlayer.Builder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build(),
            Random(7),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val callback = LibrarySessionCallback(
            FakeFavoritesRepository(),
            scope,
            context.packageName,
            SleepTimer(scope, { 0L }, NoopTarget()),
        )
        session = MediaLibrarySession.Builder(context, player, callback).setId("test").build()
        val future = MediaController.Builder(context, session.token).buildAsync()
        controller = idleUntil { if (future.isDone) future.get() else null }
    }

    @After fun tearDown() {
        controller.release()
        session.release()
        player.release()
    }

    /** Runs the main looper until [probe] returns non-null; playback thread callbacks arrive in between. */
    private fun <T : Any> idleUntil(probe: () -> T?): T {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            probe()?.let { return it }
            Thread.sleep(10)
        }
        error("condition not reached")
    }

    private fun settle() {
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Play order the way the app reads it: from the controller, walking the timeline with repeat off. */
    private fun controllerOrder() = controller.queueEntries().map { it.index }

    private fun serverOrder(): List<Int> {
        val timeline = player.currentTimeline
        val order = ArrayList<Int>()
        var i = timeline.getFirstWindowIndex(true)
        while (i != -1) {
            order += i
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
        }
        return order
    }

    @Test fun shuffleTapFromEmptyWithRepeatOneStartsWithCurrent() {
        controller.repeatMode = Player.REPEAT_MODE_ONE
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 5)
        settle()
        assertEquals(5, player.currentMediaItemIndex)
        assertEquals("server order", 5, serverOrder().first())
        assertEquals("controller order", 5, controllerOrder().first())
        assertEquals((0 until 8).toList(), controllerOrder().sorted())
    }

    @Test fun shuffleTapOverExistingPlaylistWithRepeatOneStartsWithCurrent() {
        controller.setMediaItems(songs.map { it.toMediaItem() }, 2, 0)
        controller.repeatMode = Player.REPEAT_MODE_ONE
        settle()
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs.reversed(), 3)
        settle()
        assertEquals(3, player.currentMediaItemIndex)
        assertEquals("server order", 3, serverOrder().first())
        assertEquals("controller order", 3, controllerOrder().first())
    }

    @Test fun shuffleAlreadyOnThenTapStartsWithCurrent() {
        controller.shuffleModeEnabled = true
        settle()
        controller.playKeepingUserQueue(songs, 4)
        settle()
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 6)
        settle()
        assertEquals(6, player.currentMediaItemIndex)
        assertEquals("server order", 6, serverOrder().first())
        assertEquals("controller order", 6, controllerOrder().first())
    }

    @Test fun userQueueStillFollowsCurrentAfterShuffleTap() {
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 4)
        settle()
        controller.addToUserQueue(listOf(song(100), song(101)))
        settle()
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 1)
        settle()
        val order = controllerOrder()
        assertEquals(order, serverOrder())
        assertEquals(1, order.first())
        assertEquals(listOf(100L, 101L), controller.queueEntries().drop(1).take(2).map { it.item.songId })
    }

    @Test fun nextMovesOnAfterShuffleTapWithRepeatOneAndSwitchesToRepeatAll() {
        controller.repeatMode = Player.REPEAT_MODE_ONE
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 5)
        settle()
        val expected = serverOrder()[1]
        controller.seekToNextMediaItem()
        settle()
        assertEquals(expected, player.currentMediaItemIndex)
        assertEquals(Player.REPEAT_MODE_ALL, controller.repeatMode)
    }

    private fun goToLastWithRepeatOne(): Pair<Int, Int> {
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 5)
        settle()
        val order = serverOrder()
        controller.seekToDefaultPosition(order.last())
        controller.repeatMode = Player.REPEAT_MODE_ONE
        settle()
        assertEquals(order.last(), player.currentMediaItemIndex)
        assertEquals(Player.REPEAT_MODE_ONE, controller.repeatMode)
        return order.first() to order.last()
    }

    @Test fun nextMediaItemAtLastItemWithRepeatOneWrapsToFirstAndSwitchesToRepeatAll() {
        val (first, _) = goToLastWithRepeatOne()
        controller.seekToNextMediaItem()
        settle()
        assertEquals(Player.REPEAT_MODE_ALL, controller.repeatMode)
        assertEquals(first, player.currentMediaItemIndex)
    }

    @Test fun nextAtLastItemWithRepeatOneWrapsToFirstAndSwitchesToRepeatAll() {
        val (first, _) = goToLastWithRepeatOne()
        controller.seekToNext()
        settle()
        assertEquals(Player.REPEAT_MODE_ALL, controller.repeatMode)
        assertEquals(first, player.currentMediaItemIndex)
    }

    @Test fun controllerSeesNextAvailableAtLastItemWithRepeatOne() {
        goToLastWithRepeatOne()
        assertEquals(true, controller.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))
        assertEquals(true, controller.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
    }

    /** Sends player indices (not play-order positions). */
    private fun moveInPlayOrderThroughController(fromIndex: Int, toIndex: Int) {
        val args = Bundle().apply {
            putInt(SessionCommands.ARG_FROM_INDEX, fromIndex)
            putInt(SessionCommands.ARG_TO_INDEX, toIndex)
        }
        val future = controller.sendCustomCommand(SessionCommands.moveInPlayOrder, args)
        val result = idleUntil { if (future.isDone) future.get() else null }
        assertEquals(SessionResult.RESULT_SUCCESS, result.resultCode)
    }

    @Test fun moveInPlayOrderCommandReordersTheShuffleOrderOnTheServer() {
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 5)
        settle()
        val before = serverOrder()
        moveInPlayOrderThroughController(before[6], before[1])
        settle()
        val expected = before.toMutableList().apply { add(1, removeAt(6)) }
        assertEquals("server order", expected, serverOrder())
        assertEquals("controller order", expected, controllerOrder())
        assertEquals(5, player.currentMediaItemIndex)
        assertEquals((0 until 8).toList(), expected.sorted())
    }

    @Test fun movingTheCurrentSongAwayThroughTheCommandSurvivesTheOrderGuard() {
        controller.shuffleModeEnabled = true
        controller.playKeepingUserQueue(songs, 5)
        // No full settle: the guard may still be armed when the command arrives. The items must be there, though.
        idleUntil { if (player.mediaItemCount == songs.size) true else null }
        moveInPlayOrderThroughController(serverOrder()[0], serverOrder()[4])
        settle()
        val order = serverOrder()
        assertEquals(5, order[4])
        assertEquals(5, player.currentMediaItemIndex)
    }
}
