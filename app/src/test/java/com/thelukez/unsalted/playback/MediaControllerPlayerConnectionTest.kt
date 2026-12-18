package com.thelukez.unsalted.playback

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.thelukez.unsalted.data.artwork.ArtworkVersions
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.domain.playback.toExtras
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog
import java.time.Duration
import kotlin.random.Random

/** The connection against a real session in this process, connected through its controller seam. */
@RunWith(RobolectricTestRunner::class)
class MediaControllerPlayerConnectionTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val songs = (0L until 4L).map { song(it + 10) }
    private val artworkVersions = ArtworkVersions()
    private lateinit var player: ShufflingPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var connection: MediaControllerPlayerConnection
    private var nowMs = 0L

    private val owner = object : LifecycleOwner {
        override val lifecycle: Lifecycle get() = error("not used")
    }

    private class NoopTarget : SleepTimerTarget {
        override var volume = 1f
        override var pauseAtEndOfMediaItems = false
        override fun pause() = Unit
    }

    @Before fun setUp() {
        player = ShufflingPlayer(
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(FakeMediaSourceFactory())
                // The tests move Robolectric's fake clock by minutes while ExoPlayer's real playback thread runs in
                // real time. A slow thread then looks "stuck" and the player stops with ERROR_CODE_TIMEOUT.
                .setStuckPlayingDetectionTimeoutMs(Int.MAX_VALUE)
                .setStuckPlayingNotEndingTimeoutMs(Int.MAX_VALUE)
                .build(),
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
        connection = MediaControllerPlayerConnection(
            artworkVersions,
            { listener -> MediaController.Builder(context, session.token).setListener(listener).buildAsync() },
            { nowMs },
        )
    }

    @After fun tearDown() {
        connection.onStop(owner)
        session.release()
        player.release()
    }

    private fun settle() {
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun connect() {
        connection.onStart(owner)
        repeat(200) {
            settle()
            if (connection.state.value.isConnected) return
        }
        error("not connected")
    }

    /** Session extras that carry only the timer must not make the connection forget the audio session id. */
    @Test fun extrasWithoutSessionIdKeepTheKnownId() {
        session.setSessionExtras(serviceSessionExtras(42, SleepTimerState.Off))
        connect()
        settle()
        assertEquals(42, connection.audioSessionId.value)

        session.setSessionExtras(SleepTimerState.EndOfTrack.toExtras())
        settle()

        assertEquals(SleepTimerState.EndOfTrack, connection.sleepTimer.value)
        assertEquals(42, connection.audioSessionId.value)
    }

    @Test fun staleHoldIsDroppedOnLateConnect() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        connect()
        player.stop()
        connection.onStop(owner)
        settle()
        val hold = EditHold(songId = 11, index = 1, positionMs = 5_000, wasPlaying = true)
        runBlocking { connection.refreshSongs(listOf(songs[1].copy(title = "Edited")), hold) }
        nowMs += 30_001

        connect()
        settle()

        // The metadata still catches up, but a much later app open must not start playback.
        assertEquals("Edited", player.getMediaItemAt(1).mediaMetadata.title.toString())
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertFalse(player.playWhenReady)
    }

    /** A refreshed item carries the edited song's cover version, so caches keyed by artwork URI reload. */
    @Test fun refreshCarriesTheEditedSongsArtworkVersion() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 0, 0)
        connect()
        artworkVersions.coversEdited(listOf(songs[1].id), listOf(songs[1].albumId))

        runBlocking { connection.refreshSongs(listOf(songs[1]), null) }
        settle()

        assertEquals(songArtUri(songs[1].id, 1), player.getMediaItemAt(1).mediaMetadata.artworkUri)
    }

    @Test fun refreshWhileDisconnectedIsAppliedOnNextConnect() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        connect()
        // A batch held song 11 and the app went to the background before the write finished.
        player.stop()
        connection.onStop(owner)
        settle()
        val hold = EditHold(songId = 11, index = 1, positionMs = 5_000, wasPlaying = true)
        runBlocking { connection.refreshSongs(listOf(songs[1].copy(title = "Edited")), hold) }
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertEquals("Song 11", player.getMediaItemAt(1).mediaMetadata.title.toString())

        connect()
        settle()

        assertEquals("Edited", player.getMediaItemAt(1).mediaMetadata.title.toString())
        assertEquals(1, player.currentMediaItemIndex)
        assertTrue(player.playbackState != Player.STATE_IDLE)
        assertTrue(player.playWhenReady)
        assertTrue("position ${player.currentPosition}", player.currentPosition >= 5_000)
    }

    /**
     * A paused ExoPlayer keeps buffering and a seek re-reads the file, so a paused prepared song is stopped before the
     * write too. Nothing plays, so the stop is not waited for.
     */
    @Test fun pausedCurrentSongIsStoppedBeforeTheWrite() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        assertTrue(player.playbackState != Player.STATE_IDLE)

        val hold = runBlocking { connection.holdForEdit(11) }

        assertEquals(EditHold(songId = 11, index = 1, positionMs = 5_000, wasPlaying = false), hold)
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertFalse(player.playWhenReady)
    }

    /** The service's player must not read the file while it is written: a playing song is still stopped first. */
    @Test fun playingCurrentSongIsStopped() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        player.play()
        connect()
        settle()

        val hold = runBlocking { connection.holdForEdit(11) }

        assertEquals(11L, hold!!.songId)
        assertTrue(hold.wasPlaying)
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertFalse(player.playWhenReady)
    }

    @Test fun otherSongIsNotHeld() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        player.play()
        connect()
        settle()

        assertEquals(null, runBlocking { connection.holdForEdit(12) })
        settle()
        assertTrue(player.playWhenReady)
    }

    /** After the write the paused song is opened again at the same spot, still paused. */
    @Test fun refreshReopensAPausedSongAtTheSamePositionStillPaused() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        val hold = runBlocking { connection.holdForEdit(11) }!!
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)

        runBlocking { connection.refreshSongs(listOf(songs[1].copy(title = "Edited")), hold) }
        settle()

        assertTrue(player.playbackState != Player.STATE_IDLE)
        assertFalse(player.playWhenReady)
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(5_000, player.currentPosition)
        assertEquals("Edited", player.getMediaItemAt(1).mediaMetadata.title.toString())
    }

    /** A playing song is stopped and waited for, then resumed playing at the same spot. */
    @Test fun refreshResumesAPlayingSongAtTheSamePosition() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        player.play()
        connect()
        settle()
        val hold = runBlocking { connection.holdForEdit(11) }!!
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)

        runBlocking { connection.refreshSongs(listOf(songs[1]), hold) }
        settle()

        assertTrue(player.playbackState != Player.STATE_IDLE)
        assertTrue(player.playWhenReady)
        assertEquals(1, player.currentMediaItemIndex)
        assertTrue("position ${player.currentPosition}", player.currentPosition >= 5_000)
    }

    /**
     * Phone bug: play pressed while a tag write holds the song restarted preparation, so the player read the file
     * mid-write.
     */
    @Test fun playDuringHoldIsQueuedUntilTheRefresh() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        val hold = runBlocking { connection.holdForEdit(11) }!!
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)

        connection.togglePlayPause()
        settle()

        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertFalse(player.playWhenReady)

        runBlocking { connection.refreshSongs(listOf(songs[1]), hold) }
        settle()

        assertTrue(player.playbackState != Player.STATE_IDLE)
        assertTrue(player.playWhenReady)
        assertEquals(1, player.currentMediaItemIndex)
        assertTrue("position ${player.currentPosition}", player.currentPosition >= 5_000)
    }

    /** A hold nobody released (the batch was cancelled) must not swallow play for ever. */
    @Test fun playAfterAnExpiredHoldStartsAtOnce() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        runBlocking { connection.holdForEdit(11) }!!
        settle()
        nowMs += 30_001

        connection.togglePlayPause()
        settle()

        assertTrue(player.playbackState != Player.STATE_IDLE)
        assertTrue(player.playWhenReady)
    }

    /** An idle player reads nothing, so it is not held and the refresh does not start it. */
    @Test fun idleCurrentSongIsNotHeld() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        connect()
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)

        assertEquals(null, runBlocking { connection.holdForEdit(11) })
        settle()
        assertEquals(Player.STATE_IDLE, player.playbackState)
    }

    /** An ended song reads nothing either: no stop, no reopen. */
    @Test fun endedCurrentSongIsNotHeld() {
        player.setMediaItems(listOf(songs[1].toMediaItem()), 0, 0)
        player.prepare()
        connect()
        settle()
        player.play()
        repeat(50) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
            settle()
        }
        player.pause()
        assertEquals(
            "pos ${player.currentPosition} dur ${player.duration} playWhenReady ${player.playWhenReady}",
            Player.STATE_ENDED,
            player.playbackState,
        )

        assertEquals(null, runBlocking { connection.holdForEdit(11) })
        settle()
        assertEquals(Player.STATE_ENDED, player.playbackState)
    }

    private fun connectionWith(future: ListenableFuture<MediaController>) =
        MediaControllerPlayerConnection(artworkVersions, { future }, { nowMs })

    private fun buildRealController(): ListenableFuture<MediaController> =
        MediaController.Builder(context, session.token).buildAsync()

    private fun mediaIds() = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }

    @Test fun failedConnectLogsAndDropsQueuedCommands() {
        val future = SettableFuture.create<MediaController>()
        val failing = connectionWith(future)
        ShadowLog.clear()
        failing.onStart(owner)
        failing.playSongs(songs, 0)
        future.setException(IllegalStateException("service refused"))
        settle()

        assertEquals(0, player.mediaItemCount)
        assertFalse(failing.state.value.isConnected)
        // Only this class's own tag: the setUp player's wake lock manager logs a permission WARN from its playback
        // thread, which can land after the clear() above.
        val warnings = ShadowLog.getLogsForTag("PlayerConnection").filter { it.type == Log.WARN }
        assertEquals(warnings.joinToString("\n") { "${it.tag}: ${it.msg} ${it.throwable}" }, 1, warnings.size)
        assertEquals("service refused", warnings.single().throwable?.message)
    }

    @Test fun commandsQueuedBeforeConnectRunInOrder() {
        connection.onStart(owner)
        connection.playSongs(songs.take(2), 0)
        connection.playSongs(songs.drop(2), 0)
        settle()

        // The later command replaces the earlier one only if they ran in the order they were issued.
        assertEquals(listOf("12", "13"), mediaIds())
    }

    @Test fun releaseOnStopCancelsPendingConnect() {
        val future = SettableFuture.create<MediaController>()
        val pending = connectionWith(future)
        pending.onStart(owner)
        pending.playSongs(songs, 0)
        pending.onStop(owner)
        future.setFuture(buildRealController())
        settle()

        assertEquals(0, player.mediaItemCount)
        assertFalse(pending.state.value.isConnected)
        assertTrue(future.isCancelled)
    }

    @Test fun tickerStopsOnStop() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 0, 0)
        player.prepare()
        player.play()
        connect()
        settle()
        assertTrue(connection.state.value.isPlaying)
        val seen = mutableListOf<Long>()
        val collector = CoroutineScope(Dispatchers.Main.immediate).launch {
            connection.positionMs().collect { seen += it }
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue("ticks ${seen.size}", seen.size > 2)

        connection.onStop(owner)
        settle()
        val afterStop = seen.size
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

        assertEquals(afterStop, seen.size)
        collector.cancel()
    }

    /** Only logs: the phone's main thread cannot be measured here; the phone value is taken at final verification. */
    @Test fun queueEntriesOnTenThousandItemsLogsDuration() {
        player.setMediaItems((0L until 10_000L).map { song(it + 1_000).toMediaItem() }, 0, 0)
        player.shuffleModeEnabled = true
        val start = System.nanoTime()
        val entries = player.queueEntries()
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        println("queueEntries() on 10000 items (shuffled): $elapsedMs ms (Robolectric JVM)")

        assertEquals(10_000, entries.size)
    }

    @Test fun clearUserQueueReportsFalseWithoutAController() {
        assertFalse(connection.clearUserQueue())
    }

    @Test fun clearUserQueueRemovesQueuedSongsWhenConnected() {
        player.setMediaItems(
            songs.take(2).map { it.toMediaItem() } + listOf(song(50).toMediaItem().asUserQueueItem()),
            0,
            0,
        )
        connect()
        assertTrue(connection.clearUserQueue())
        settle()
        assertEquals(2, player.mediaItemCount)
    }
}
