package com.thelukez.lzmusic.playback

import android.content.Context
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.test.core.app.ApplicationProvider
import com.thelukez.lzmusic.data.artwork.ArtworkVersions
import com.thelukez.lzmusic.testing.FakeFavoritesRepository
import com.thelukez.lzmusic.testing.song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

    /** Save speed: a paused current song is not stopped before the write, so the save does not wait for the player. */
    @Test fun pausedCurrentSongIsNotStopped() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        assertTrue(player.playbackState != Player.STATE_IDLE)

        val hold = runBlocking { connection.holdForEdit(11) }

        assertEquals(EditHold(songId = 11, index = 1, positionMs = 5_000, wasPlaying = false, stopped = false), hold)
        settle()
        assertTrue(player.playbackState != Player.STATE_IDLE)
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
        assertTrue(hold.stopped)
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

    /**
     * A paused song kept its file open during the write, and the tag may have moved the audio: the refresh opens it
     * again at the same spot, still paused.
     */
    @Test fun refreshReopensAPausedSongThatWasNotStopped() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        val hold = runBlocking { connection.holdForEdit(11) }!!
        val states = mutableListOf<Int>()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                states += playbackState
            }
        })

        runBlocking { connection.refreshSongs(listOf(songs[1].copy(title = "Edited")), hold) }
        settle()

        assertTrue(states.toString(), Player.STATE_IDLE in states)
        assertTrue(player.playbackState != Player.STATE_IDLE)
        assertFalse(player.playWhenReady)
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(5_000, player.currentPosition)
        assertEquals("Edited", player.getMediaItemAt(1).mediaMetadata.title.toString())
    }

    /** Pressing play during the write of a paused song: the reopened song keeps playing. */
    @Test fun refreshKeepsASongPlayingThatStartedDuringTheWrite() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        val hold = runBlocking { connection.holdForEdit(11) }!!
        player.play()
        settle()

        runBlocking { connection.refreshSongs(listOf(songs[1]), hold) }
        settle()

        assertTrue(player.playbackState != Player.STATE_IDLE)
        assertTrue(player.playWhenReady)
        assertEquals(1, player.currentMediaItemIndex)
    }

    @Test fun refreshLeavesAStoppedPlayerAloneForAnUnstoppedHold() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 1, 5_000)
        player.prepare()
        connect()
        settle()
        val hold = runBlocking { connection.holdForEdit(11) }!!
        player.stop()
        settle()

        runBlocking { connection.refreshSongs(listOf(songs[1]), hold) }
        settle()

        assertEquals(Player.STATE_IDLE, player.playbackState)
    }
}
