package com.thelukez.lzmusic.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.test.core.app.ApplicationProvider
import com.thelukez.lzmusic.domain.playback.playOrder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class ShufflingPlayerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val items = (0 until 10).map { MediaItem.fromUri("file:///m/$it") }
    private val extra = MediaItem.fromUri("file:///m/extra")
    private lateinit var player: ShufflingPlayer

    @Before fun setUp() {
        player = shufflingPlayer(Random(3))
    }

    @After fun tearDown() = player.release()

    private fun shufflingPlayer(random: Random) = ShufflingPlayer(TestExoPlayerBuilder(context).build(), random)

    private fun ShufflingPlayer.playOrderFromCurrent(): List<Int> =
        playOrder(currentMediaItemIndex) { currentTimeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true) }

    @Test fun shuffleTapPlaysEveryItemOnceStartingWithTapped() {
        player.shuffleModeEnabled = true
        player.setMediaItems(items, 7, 0)
        val order = player.playOrderFromCurrent()
        assertEquals(7, order.first())
        assertEquals((0 until 10).toList(), order.sorted())
    }

    @Test fun playNextWhileShuffledIsNext() {
        for (seed in 0 until 20) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(items, 4, 0)
            p.addMediaItems(5, listOf(extra))
            val order = p.playOrderFromCurrent()
            assertEquals("seed $seed", listOf(4, 5), order.take(2))
            assertEquals("seed $seed", (0 until 11).toList(), order.sorted())
            p.release()
        }
    }

    @Test fun addToQueueWhileShuffledPlaysLast() {
        for (seed in 0 until 20) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(items, 4, 0)
            p.addMediaItems(10, listOf(extra))
            val order = p.playOrderFromCurrent()
            assertEquals("seed $seed", 10, order.last())
            assertEquals("seed $seed", (0 until 11).toList(), order.sorted())
            p.release()
        }
    }

    @Test fun enablingShuffleKeepsCurrentFirst() {
        player.setMediaItems(items, 6, 0)
        player.shuffleModeEnabled = true
        val order = player.playOrderFromCurrent()
        assertEquals(6, order.first())
        assertEquals((0 until 10).toList(), order.sorted())
    }
}
