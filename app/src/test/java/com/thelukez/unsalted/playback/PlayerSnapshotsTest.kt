package com.thelukez.unsalted.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.testing.song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class PlayerSnapshotsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val songs = (0L until 6L).map { song(it + 10) }
    private lateinit var player: ShufflingPlayer

    @Before fun setUp() {
        player = ShufflingPlayer(TestExoPlayerBuilder(context).build(), Random(5))
    }

    @After fun tearDown() = player.release()

    @Test fun queueIsInPlayOrderWhenShuffled() {
        player.shuffleModeEnabled = true
        player.setMediaItems(songs.map { it.toMediaItem() }, 3, 0)
        val queue = player.queueEntries()
        assertEquals(3, queue.first().index)
        assertEquals((0 until 6).toList(), queue.map { it.index }.sorted())
        assertEquals(queue.map { songs[it.index].id }, queue.map { it.item.songId })
    }

    @Test fun queueIsSequentialWhenNotShuffled() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 3, 0)
        assertEquals((0 until 6).toList(), player.queueEntries().map { it.index })
    }

    @Test fun emptyPlayerHasEmptyQueueAndNoCurrent() {
        assertEquals(emptyList<QueueEntry>(), player.queueEntries())
        val state = player.toPlayerState()
        assertEquals(null, state.current)
        assertEquals(-1, state.currentIndex)
        assertEquals(true, state.isConnected)
    }

    @Test fun foreignItemsAreSkippedKeepingPlayerIndices() {
        val foreign = MediaItem.Builder().setMediaId("not-a-song").setUri("file:///x").build()
        player.setMediaItems(listOf(songs[0].toMediaItem(), foreign, songs[1].toMediaItem()))
        assertEquals(listOf(0, 2), player.queueEntries().map { it.index })
        player.seekToDefaultPosition(1)
        val state = player.toPlayerState()
        assertEquals(null, state.current)
        assertEquals(1, state.currentIndex)
    }

    @Test fun stateReflectsCurrentItemAndMode() {
        player.setMediaItems(songs.map { it.toMediaItem() }, 2, 0)
        player.shuffleModeEnabled = true
        player.repeatMode = Player.REPEAT_MODE_ONE
        val state = player.toPlayerState()
        assertEquals(songs[2].id, state.current!!.songId)
        assertEquals(2, state.currentIndex)
        assertEquals(PlayMode(shuffle = true, repeat = RepeatMode.One), state.playMode)
    }

    private fun mixedItems() = listOf(
        songs[0].toMediaItem(),
        songs[1].toMediaItem(),
        songs[2].toMediaItem().asUserQueueItem(),
        songs[3].toMediaItem().asUserQueueItem(),
        songs[4].toMediaItem(),
    )

    @Test fun queueEntriesReportUserQueuedItems() {
        player.setMediaItems(mixedItems(), 0, 0)
        assertEquals(listOf(false, false, true, true, false), player.queueEntries().map { it.userQueued })
    }

    @Test fun queueEntriesReportUserQueuedItemsWhenShuffled() {
        player.shuffleModeEnabled = true
        player.setMediaItems(mixedItems(), 1, 0)
        val queue = player.queueEntries()
        assertEquals(listOf(true, true), queue.filter { it.index in 2..3 }.map { it.userQueued })
        assertEquals(listOf(false, false, false), queue.filter { it.index !in 2..3 }.map { it.userQueued })
        // Current item first, then the queued run, in play order.
        assertEquals(listOf(1, 2, 3), queue.take(3).map { it.index })
        assertEquals(listOf(false, true, true), queue.take(3).map { it.userQueued })
    }
}
