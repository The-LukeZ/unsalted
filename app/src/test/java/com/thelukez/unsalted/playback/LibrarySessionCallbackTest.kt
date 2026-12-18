package com.thelukez.unsalted.playback

import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.domain.playback.nextInCycle
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.random.Random

/**
 * What each kind of controller may do through the real session: the app's own UI, and another app. The
 * media notification controller cannot be created in a unit test; its rule is [canUseCustomCommands] and
 * [canUseOwnUiCommands], which [SessionCommandsTest] covers.
 */
@RunWith(RobolectricTestRunner::class)
class LibrarySessionCallbackTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val favorites = FakeFavoritesRepository()
    private val songs = (0L until 4L).map { song(it + 10) }
    private lateinit var player: ShufflingPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var sleepTimer: SleepTimer
    private lateinit var controller: MediaController

    private class NoopTarget : SleepTimerTarget {
        override var volume = 1f
        override var pauseAtEndOfMediaItems = false
        override fun pause() = Unit
    }

    /**
     * Starts the session with [ownPackage] as the app's own package and connects one controller from this test's
     * package. Passing this package makes it the app's own UI; any other package makes it another app. (A
     * controller cannot pose as another package: the session checks the package against the caller.)
     */
    private fun start(ownPackage: String) {
        player = ShufflingPlayer(
            ExoPlayer.Builder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build(),
            Random(7),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        sleepTimer = SleepTimer(scope, { 0L }, NoopTarget())
        val callback = LibrarySessionCallback(favorites, scope, ownPackage, sleepTimer)
        session = MediaLibrarySession.Builder(context, player, callback).setId("callbacks").build()
        val future = MediaController.Builder(context, session.token).buildAsync()
        controller = idleUntil { if (future.isDone) future.get() else null }
    }

    private fun startAsOwnUi() = start(context.packageName)

    private fun startAsAnotherApp() = start("com.example.not.this.app")

    @After fun tearDown() {
        if (::controller.isInitialized) controller.release()
        if (::session.isInitialized) session.release()
        if (::player.isInitialized) player.release()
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

    private fun MediaController.send(command: SessionCommand, args: Bundle = Bundle.EMPTY): SessionResult {
        val future = sendCustomCommand(command, args)
        return idleUntil { if (future.isDone) future.get() else null }
    }

    private fun sleepArgs(durationMs: Long) = Bundle().apply { putLong(SessionCommands.ARG_DURATION_MS, durationMs) }

    private val ownUiOnlyCommands = listOf(
        SessionCommands.setSleepTimer,
        SessionCommands.cancelSleepTimer,
        SessionCommands.moveInPlayOrder,
    )
    private val trustedCommands = listOf(SessionCommands.cyclePlayMode, SessionCommands.toggleFavorite)

    @Test fun ownUiGetsEveryCustomCommand() {
        startAsOwnUi()
        for (command in ownUiOnlyCommands + trustedCommands) {
            assertTrue(command.customAction, controller.isSessionCommandAvailable(command))
        }
    }

    // The test process counts as system-trusted (so it keeps the play mode and heart commands, as Auto would),
    // which is why only the own-UI commands are checked here.
    @Test fun anotherAppGetsNoOwnUiCommand() {
        startAsAnotherApp()
        for (command in ownUiOnlyCommands) {
            assertFalse(command.customAction, controller.isSessionCommandAvailable(command))
        }
    }

    @Test fun anotherAppIsRefusedWhenItSendsAnOwnUiCommandAnyway() {
        startAsAnotherApp()
        val result = controller.send(SessionCommands.setSleepTimer, sleepArgs(60_000))
        assertEquals(SessionResult.RESULT_ERROR_PERMISSION_DENIED, result.resultCode)
        assertEquals(SleepTimerState.Off, sleepTimer.state.value)
        val cancel = controller.send(SessionCommands.cancelSleepTimer)
        assertEquals(SessionResult.RESULT_ERROR_PERMISSION_DENIED, cancel.resultCode)
    }

    @Test fun sleepTimerCommandStartsAndCancelsTheTimer() {
        startAsOwnUi()
        assertEquals(
            SessionResult.RESULT_SUCCESS,
            controller.send(SessionCommands.setSleepTimer, sleepArgs(60_000)).resultCode,
        )
        assertEquals(SleepTimerState.Until(60_000), sleepTimer.state.value)
        assertEquals(SessionResult.RESULT_SUCCESS, controller.send(SessionCommands.cancelSleepTimer).resultCode)
        assertEquals(SleepTimerState.Off, sleepTimer.state.value)
    }

    @Test fun sleepTimerCommandAcceptsTheLongestTimer() {
        startAsOwnUi()
        val longest = SleepTimer.MAX_MINUTES * 60_000L
        assertEquals(
            SessionResult.RESULT_SUCCESS,
            controller.send(SessionCommands.setSleepTimer, sleepArgs(longest)).resultCode,
        )
        assertEquals(SleepTimerState.Until(longest), sleepTimer.state.value)
    }

    @Test fun sleepTimerCommandEndOfTrackWaitsForTheSongToEnd() {
        startAsOwnUi()
        val args = sleepArgs(SessionCommands.END_OF_TRACK)
        assertEquals(SessionResult.RESULT_SUCCESS, controller.send(SessionCommands.setSleepTimer, args).resultCode)
        assertEquals(SleepTimerState.EndOfTrack, sleepTimer.state.value)
    }

    @Test fun sleepTimerCommandWithoutADurationIsABadValue() {
        startAsOwnUi()
        assertEquals(SessionResult.RESULT_ERROR_BAD_VALUE, controller.send(SessionCommands.setSleepTimer).resultCode)
        assertEquals(
            SessionResult.RESULT_ERROR_BAD_VALUE,
            controller.send(SessionCommands.setSleepTimer, sleepArgs(0)).resultCode,
        )
        assertEquals(
            SessionResult.RESULT_ERROR_BAD_VALUE,
            controller.send(SessionCommands.setSleepTimer, sleepArgs(-5)).resultCode,
        )
        assertEquals(SleepTimerState.Off, sleepTimer.state.value)
    }

    @Test fun cyclePlayModeStepsThePlayersMode() {
        startAsOwnUi()
        var expected = PlayMode()
        repeat(4) {
            expected = expected.nextInCycle()
            assertEquals(SessionResult.RESULT_SUCCESS, controller.send(SessionCommands.cyclePlayMode).resultCode)
            assertEquals(expected, player.playMode())
        }
        assertEquals(PlayMode(), player.playMode())
    }

    @Test fun toggleFavoriteTogglesTheCurrentSong() {
        startAsOwnUi()
        controller.setMediaItems(songs.map { it.toMediaItem() }, 2, 0)
        idleUntil { if (player.mediaItemCount == songs.size) true else null }
        assertEquals(SessionResult.RESULT_SUCCESS, controller.send(SessionCommands.toggleFavorite).resultCode)
        assertEquals(setOf(songs[2].id), favorites.ids.value)
        controller.send(SessionCommands.toggleFavorite)
        assertEquals(emptySet<Long>(), favorites.ids.value)
    }

    @Test fun toggleFavoriteWithoutACurrentSongChangesNothing() {
        startAsOwnUi()
        assertEquals(SessionResult.RESULT_SUCCESS, controller.send(SessionCommands.toggleFavorite).resultCode)
        assertEquals(emptySet<Long>(), favorites.ids.value)
    }

    @Test fun moveInPlayOrderIsAnsweredForTheOwnUi() {
        startAsOwnUi()
        controller.setMediaItems(songs.map { it.toMediaItem() }, 0, 0)
        idleUntil { if (player.mediaItemCount == songs.size) true else null }
        val args = Bundle().apply {
            putInt(SessionCommands.ARG_FROM_INDEX, 3)
            putInt(SessionCommands.ARG_TO_INDEX, 1)
        }
        assertEquals(SessionResult.RESULT_SUCCESS, controller.send(SessionCommands.moveInPlayOrder, args).resultCode)
    }
}
