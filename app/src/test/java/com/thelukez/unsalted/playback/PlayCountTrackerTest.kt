package com.thelukez.unsalted.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.test.utils.StubPlayer
import com.thelukez.unsalted.data.repository.PlayStatsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A fake player and a virtual clock: [advance] moves the clock and the coroutine time together, the way real time
 * passes while playing. The listener methods are called directly, as the player would.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayCountTrackerTest {
    private class FakePlayer : StubPlayer() {
        /** Drives `isPlaying`, which the base class derives from the state, play-when-ready and suppression. */
        var playing = false
        var released = false
        override fun addListener(listener: Player.Listener) = Unit
        override fun removeListener(listener: Player.Listener) { released = true }
        override fun getPlaybackState(): Int = Player.STATE_READY
        override fun getPlayWhenReady(): Boolean = playing
        override fun getPlaybackSuppressionReason(): Int = Player.PLAYBACK_SUPPRESSION_REASON_NONE
    }

    private class RecordingStats : PlayStatsRepository {
        val plays = mutableListOf<Long>()
        override suspend fun recordPlay(songId: Long) {
            plays += songId
        }
    }

    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val player = FakePlayer()
    private val stats = RecordingStats()
    private var nowMs = 1_000L
    private lateinit var tracker: PlayCountTracker

    @Before fun setUp() {
        tracker = PlayCountTracker(player, stats, CoroutineScope(dispatcher), CoroutineScope(dispatcher)) { nowMs }
    }

    @After fun tearDown() = tracker.release()

    private fun item(id: Long, durationMs: Long): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setMediaMetadata(MediaMetadata.Builder().setDurationMs(durationMs).build())
        .build()

    private fun start(id: Long, durationMs: Long, playing: Boolean = true) {
        player.playing = playing
        tracker.onMediaItemTransition(item(id, durationMs), Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        scheduler.runCurrent()
    }

    private fun setPlaying(playing: Boolean) {
        player.playing = playing
        tracker.onIsPlayingChanged(playing)
        scheduler.runCurrent()
    }

    /** Lets [ms] pass for the clock and for coroutine time. */
    private fun advance(ms: Long) {
        nowMs += ms
        scheduler.advanceTimeBy(ms)
        scheduler.runCurrent()
    }

    @Test fun countsOnceAtHalfDuration() {
        start(1, durationMs = 100_000)
        advance(49_999)
        assertTrue(stats.plays.isEmpty())
        advance(1)
        assertEquals(listOf(1L), stats.plays)
        // Neither more listening nor leaving the song counts it a second time.
        advance(200_000)
        tracker.onMediaItemTransition(item(2, 100_000), Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        scheduler.runCurrent()
        assertEquals(listOf(1L), stats.plays)
    }

    @Test fun countsAtFourMinutes() {
        start(1, durationMs = 20 * 60_000L)
        advance(239_999)
        assertTrue(stats.plays.isEmpty())
        advance(1)
        assertEquals(listOf(1L), stats.plays)
    }

    @Test fun pauseBeforeThresholdDoesNotCount() {
        start(1, durationMs = 100_000)
        advance(30_000)
        setPlaying(false)
        advance(600_000)
        tracker.onMediaItemTransition(item(2, 100_000), Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        scheduler.runCurrent()
        assertTrue(stats.plays.isEmpty())
    }

    @Test fun pausedTimeDoesNotAddUpAndPlayingAgainFinishesTheCount() {
        start(1, durationMs = 100_000)
        advance(30_000)
        setPlaying(false)
        advance(600_000)
        setPlaying(true)
        advance(19_999)
        assertTrue(stats.plays.isEmpty())
        advance(1)
        assertEquals(listOf(1L), stats.plays)
    }

    @Test fun countsWhenReleasedRightAfterThreshold() {
        start(1, durationMs = 100_000)
        // The clock passes the threshold but the wait has not fired yet when the service goes away.
        nowMs += 50_000
        tracker.release()
        scheduler.runCurrent()
        assertEquals(listOf(1L), stats.plays)
        assertTrue(player.released)
    }

    @Test fun releaseBeforeThresholdCountsNothing() {
        start(1, durationMs = 100_000)
        advance(10_000)
        tracker.release()
        scheduler.advanceUntilIdle()
        assertTrue(stats.plays.isEmpty())
    }
}
