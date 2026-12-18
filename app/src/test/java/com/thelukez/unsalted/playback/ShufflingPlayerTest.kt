package com.thelukez.unsalted.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.domain.playback.playOrder
import com.thelukez.unsalted.testing.song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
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

    @Test fun unflaggedInsertRightAfterCurrentWhileShuffledPlaysLast() {
        for (seed in 0 until 20) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(items, 4, 0)
            p.addMediaItems(5, listOf(extra))
            val order = p.playOrderFromCurrent()
            assertEquals("seed $seed", 5, order.last())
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

    private fun queued(n: Int) = MediaItem.fromUri("file:///m/q$n").asUserQueueItem()

    @Test fun queuedItemsWhileShuffledGoAfterTheQueuedBlockInOrder() {
        for (seed in 0 until 20) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(items, 4, 0)
            p.addMediaItems(5, listOf(queued(1)))
            p.addMediaItems(6, listOf(queued(2)))
            p.addMediaItems(7, listOf(queued(3)))
            val order = p.playOrderFromCurrent()
            assertEquals("seed $seed", listOf(4, 5, 6, 7), order.take(4))
            assertEquals("seed $seed", (0 until 13).toList(), order.sorted())
            p.release()
        }
    }

    @Test fun reshuffleKeepsQueuedItemsRightAfterCurrent() {
        for (seed in 0 until 20) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(items.take(3) + listOf(queued(1), queued(2)) + items.drop(3), 2, 0)
            val order = p.playOrderFromCurrent()
            assertEquals("seed $seed", listOf(2, 3, 4), order.take(3))
            assertEquals("seed $seed", (0 until 12).toList(), order.sorted())
            p.release()
        }
    }

    @Test fun reshuffleKeepsQueuedBlockInPlayOrder() {
        val exo = TestExoPlayerBuilder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build()
        val p = ShufflingPlayer(exo, Random(3))
        p.shuffleModeEnabled = true
        // Indices: 0 1 2 context, 3 and 4 queued, 5 to 11 context. 2 is playing.
        p.setMediaItems(items.take(3) + listOf(queued(1), queued(2)) + items.drop(3), 2, 0)
        // Some other writer puts the current item second, with the queued items dragged to 4 before 3.
        exo.setShuffleOrder(DefaultShuffleOrder(intArrayOf(0, 2, 4, 3, 1, 5, 6, 7, 8, 9, 10, 11), 1))
        val order = p.playOrderFromCurrent()
        assertEquals(listOf(2, 4, 3), order.take(3))
        assertEquals((0 until 12).toList(), order.sorted())
        p.release()
    }

    @Test fun addToEmptyQueueWithShuffleShuffles() {
        val many = (0 until 20).map { MediaItem.fromUri("file:///m/many$it") }
        player.shuffleModeEnabled = true
        player.addMediaItems(many)
        val order = player.fullOrder()
        assertEquals(player.currentMediaItemIndex, order.first())
        assertEquals((0 until 20).toList(), order.sorted())
        assertNotEquals((0 until 20).toList(), order)
    }

    private fun idItem(n: Int) = MediaItem.Builder().setMediaId("m$n").setUri("file:///m/m$n").build()

    private fun ShufflingPlayer.fullOrderIds(): List<String> = fullOrder().map { getMediaItemAt(it).mediaId }

    @Test fun moveKeepsPlayOrderWithShuffle() {
        val many = (0 until 10).map(::idItem)
        for (seed in 0 until 20) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(many, 4, 0)
            val before = p.fullOrderIds()
            p.moveMediaItems(2, 4, 0)
            assertEquals("seed $seed block", before, p.fullOrderIds())
            assertEquals("seed $seed current", "m4", p.currentMediaItem!!.mediaId)
            p.moveMediaItem(1, 8)
            assertEquals("seed $seed single", before, p.fullOrderIds())
            p.release()
        }
    }

    @Test fun moveWithIndicesPastTheEndIsClampedAndKeepsPlayOrderWithShuffle() {
        val many = (0 until 10).map(::idItem)
        for (seed in 0 until 10) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(many, 4, 0)
            val before = p.fullOrderIds()
            // toIndex past the end: ExoPlayer clamps it, here to a no-op.
            p.moveMediaItems(0, 100, 0)
            assertEquals("seed $seed to past end", before, p.fullOrderIds())
            // fromIndex at or past the end: nothing to move.
            p.moveMediaItems(10, 100, 0)
            assertEquals("seed $seed from past end", before, p.fullOrderIds())
            p.moveMediaItem(10, 0)
            assertEquals("seed $seed single past end", before, p.fullOrderIds())
            // toIndex past the end with a real block: items 7 to 9 move to the front.
            p.moveMediaItems(7, 100, 0)
            assertEquals("seed $seed clamped block", before, p.fullOrderIds())
            p.release()
        }
    }

    @Test fun moveWithShuffleOffLeavesTheItemListMoved() {
        val many = (0 until 6).map(::idItem)
        player.setMediaItems(many, 0, 0)
        player.moveMediaItem(0, 5)
        assertEquals(listOf("m1", "m2", "m3", "m4", "m5", "m0"), (0 until 6).map { player.getMediaItemAt(it).mediaId })
    }

    @Test fun commandListenersNeverSeeTheRawCommandSetWithRepeatOne() {
        val p = shufflingPlayer(Random(3))
        p.setMediaItems(items, 5, 0)
        p.repeatMode = Player.REPEAT_MODE_ONE
        val seen = mutableListOf<Player.Commands>()
        p.addListener(object : Player.Listener {
            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                seen += availableCommands
            }
        })
        // At the last item ExoPlayer drops the Next commands with repeat one; ours stay.
        p.seekToDefaultPosition(9)
        ShadowLooper.idleMainLooper()
        assertTrue("an event arrived", seen.isNotEmpty())
        seen.forEach { assertTrue(it.contains(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)) }
        p.release()
    }

    private fun ShufflingPlayer.nextInPlayOrder(from: Int): Int =
        currentTimeline.getNextWindowIndex(from, Player.REPEAT_MODE_OFF, shuffleModeEnabled)

    @Test fun nextOnRepeatOneSwitchesToRepeatAllAndMovesOn() {
        player.setMediaItems(items, 3, 0)
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.seekToNextMediaItem()
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertEquals(4, player.currentMediaItemIndex)
    }

    @Test fun seekToNextOnRepeatOneSwitchesToRepeatAllAndMovesOn() {
        player.setMediaItems(items, 3, 0)
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.seekToNext()
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertEquals(4, player.currentMediaItemIndex)
    }

    @Test fun nextOnRepeatOneFollowsTheShuffleOrder() {
        for (seed in 0 until 10) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.setMediaItems(items, 6, 0)
            p.repeatMode = Player.REPEAT_MODE_ONE
            val expected = p.nextInPlayOrder(6)
            p.seekToNextMediaItem()
            assertEquals("seed $seed", Player.REPEAT_MODE_ALL, p.repeatMode)
            assertEquals("seed $seed", expected, p.currentMediaItemIndex)
            p.release()
        }
    }

    @Test fun nextOnRepeatOneAtLastItemWrapsToTheFirst() {
        player.setMediaItems(items, 9, 0)
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.seekToNextMediaItem()
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertEquals(0, player.currentMediaItemIndex)
    }

    @Test fun nextLeavesOtherRepeatModesAlone() {
        for (mode in listOf(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)) {
            val p = shufflingPlayer(Random(1))
            p.setMediaItems(items, 3, 0)
            p.repeatMode = mode
            p.seekToNextMediaItem()
            assertEquals(mode, p.repeatMode)
            assertEquals(4, p.currentMediaItemIndex)
            p.release()
        }
    }

    @Test fun previousOnRepeatOneKeepsRepeatOne() {
        player.setMediaItems(items, 3, 0)
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.seekToPreviousMediaItem()
        assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
        assertEquals(2, player.currentMediaItemIndex)
    }

    @Test fun nextOnAnEmptyPlayerKeepsRepeatOne() {
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.seekToNextMediaItem()
        player.seekToNext()
        assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
    }

    @Test fun repeatOneStillRepeatsTheSongWhenItEnds() {
        val exo = TestExoPlayerBuilder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build()
        val p = ShufflingPlayer(exo, Random(3))
        p.setMediaItems(items.take(3), 1, 0)
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.prepare()
        p.play()
        TestPlayerRunHelper.runUntilPositionDiscontinuity(exo, Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
        assertEquals(1, p.currentMediaItemIndex)
        assertEquals(Player.REPEAT_MODE_ONE, p.repeatMode)
        p.release()
    }

    @Test fun anOrderThatDoesNotStartWithTheCurrentItemIsCorrectedRightAway() {
        val exo = TestExoPlayerBuilder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build()
        val p = ShufflingPlayer(exo, Random(3))
        p.shuffleModeEnabled = true
        p.setMediaItems(items, 4, 0)
        // Some other writer puts the current item last.
        exo.setShuffleOrder(DefaultShuffleOrder(intArrayOf(0, 1, 2, 3, 5, 6, 7, 8, 9, 4), 1))
        val order = p.playOrderFromCurrent()
        assertEquals(4, order.first())
        assertEquals((0 until 10).toList(), order.sorted())
        p.release()
    }

    /** The whole play order from the first item, played items included (what the queue screen lists). */
    private fun ShufflingPlayer.fullOrder(): List<Int> =
        playOrder(currentTimeline.getFirstWindowIndex(true)) {
            currentTimeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true)
        }

    private fun List<Int>.moved(from: Int, to: Int): List<Int> = toMutableList().apply { add(to, removeAt(from)) }

    /**
     * Moves the entry at play-order position [from] to position [to]: [ShufflingPlayer.moveInPlayOrder] takes player
     * indices.
     */
    private fun ShufflingPlayer.moveInPlayOrderPositions(from: Int, to: Int) {
        val order = fullOrder()
        moveInPlayOrder(order[from], order[to])
    }

    @Test fun moveInPlayOrderTakesPlayerIndices() {
        player.shuffleModeEnabled = true
        player.setMediaItems(items, 4, 0)
        val before = player.fullOrder()
        val fromIndex = before[7]
        val toIndex = before[2]
        player.moveInPlayOrder(fromIndex, toIndex)
        assertEquals(before.moved(7, 2), player.fullOrder())
    }

    @Test fun moveInPlayOrderProducesTheDraggedOrder() {
        for (seed in 0 until 10) {
            for ((from, to) in listOf(0 to 4, 7 to 1, 3 to 9, 9 to 0, 5 to 6, 2 to 2)) {
                val p = shufflingPlayer(Random(seed))
                p.shuffleModeEnabled = true
                p.setMediaItems(items, 4, 0)
                val before = p.fullOrder()
                p.moveInPlayOrderPositions(from, to)
                assertEquals("seed $seed $from to $to", before.moved(from, to), p.fullOrder())
                p.release()
            }
        }
    }

    @Test fun moveInPlayOrderKeepsTheCurrentItemAndItsPosition() {
        player.shuffleModeEnabled = true
        player.setMediaItems(items, 4, 1_500)
        val before = player.fullOrder()
        player.moveInPlayOrderPositions(6, 2)
        assertEquals(4, player.currentMediaItemIndex)
        assertEquals(1_500L, player.currentPosition)
        assertEquals(10, player.mediaItemCount)
        assertEquals(
            items.map { it.localConfiguration!!.uri },
            (0 until 10).map { player.getMediaItemAt(it).localConfiguration!!.uri },
        )
        assertEquals(before.moved(6, 2), player.fullOrder())
    }

    @Test fun movingJustAfterTheCurrentItemMakesItNext() {
        player.shuffleModeEnabled = true
        player.setMediaItems(items, 4, 0)
        val order = player.fullOrder()
        val dragged = order[8]
        player.moveInPlayOrderPositions(8, 1)
        player.seekToNextMediaItem()
        assertEquals(dragged, player.currentMediaItemIndex)
    }

    @Test fun movingTheCurrentItemAwayDoesNotReshuffleWhileTheOrderGuardIsStillArmed() {
        player.shuffleModeEnabled = true
        player.setMediaItems(items, 4, 0)
        val before = player.fullOrder()
        assertEquals(4, before.first())
        player.moveInPlayOrderPositions(0, 3)
        assertEquals(before.moved(0, 3), player.fullOrder())
        assertEquals(4, player.currentMediaItemIndex)
    }

    @Test fun moveInPlayOrderIgnoresBadArgumentsAndShuffleOff() {
        player.setMediaItems(items, 4, 0)
        player.moveInPlayOrder(1, 3)
        assertEquals((0 until 10).toList(), player.fullOrderUnshuffled())
        player.shuffleModeEnabled = true
        val before = player.fullOrder()
        player.moveInPlayOrder(-1, 3)
        player.moveInPlayOrder(2, 10)
        player.moveInPlayOrder(10, 0)
        assertEquals(before, player.fullOrder())
    }

    private fun ShufflingPlayer.fullOrderUnshuffled(): List<Int> =
        playOrder(currentTimeline.getFirstWindowIndex(false)) {
            currentTimeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, false)
        }

    @Test fun userQueueFollowsThePlayOrderAfterAShuffledReorder() {
        val songs = (0L until 8L).map { song(it + 10) }
        player.shuffleModeEnabled = true
        player.playKeepingUserQueue(songs, 2)
        player.addToUserQueue(listOf(song(100), song(101)))
        val queued = player.userQueueIndices()
        assertEquals(listOf("100", "101"), queued.map { player.getMediaItemAt(it).mediaId })
        val last = player.fullOrder().size - 1
        // A context song dragged between the queued songs does not end the queue: both are still ahead.
        player.moveInPlayOrderPositions(last, 2)
        assertEquals(queued, player.userQueueIndices())
        // Starting a new context keeps what is still queued right after the new current song.
        player.playKeepingUserQueue(songs, 5)
        val order = player.playOrderFromCurrent().map { player.getMediaItemAt(it).mediaId }
        assertEquals(listOf("100", "101"), order.subList(1, 3))
    }

    @Test fun aQueuedSongDraggedOutOfTheQueueRunIsStillQueued() {
        val songs = (0L until 8L).map { song(it + 10) }
        player.shuffleModeEnabled = true
        player.playKeepingUserQueue(songs, 2)
        player.addToUserQueue(listOf(song(100), song(101)))
        val queued = player.userQueueIndices()
        player.moveInPlayOrderPositions(1, player.fullOrder().size - 1)
        // Play order is now 101 first, 100 last; both are still ahead of the current song.
        assertEquals(queued.reversed(), player.userQueueIndices())
    }

    private val idItems = (0 until 4).map { MediaItem.Builder().setMediaId("s$it").setUri("file:///m/s$it").build() }
    private val idItemIds = idItems.map { it.mediaId }

    @Test fun armedOrderIsUsedBySetMediaItems() {
        player.shuffleModeEnabled = true
        player.useOrderOnNextSet(idItemIds, intArrayOf(3, 0, 2, 1))
        player.setMediaItems(idItems, 3, 0)
        assertEquals(listOf(3, 0, 2, 1), player.fullOrder())
        assertEquals(3, player.currentMediaItemIndex)
    }

    @Test fun armedOrderIgnoredWhenIdsDiffer() {
        for (seed in 0 until 10) {
            val p = shufflingPlayer(Random(seed))
            p.shuffleModeEnabled = true
            p.useOrderOnNextSet(listOf("a", "b", "c", "d"), intArrayOf(3, 0, 2, 1))
            p.setMediaItems(idItems, 2, 0)
            val order = p.playOrderFromCurrent()
            assertEquals("seed $seed", 2, order.first())
            assertEquals("seed $seed", (0 until 4).toList(), order.sorted())
            p.release()
        }
    }

    @Test fun armedOrderUsedOnlyOnce() {
        player.shuffleModeEnabled = true
        player.useOrderOnNextSet(idItemIds, intArrayOf(3, 0, 2, 1))
        player.setMediaItems(idItems, 1, 0)
        assertEquals(listOf(3, 0, 2, 1), player.fullOrder())
        player.setMediaItems(idItems, 1, 0)
        assertEquals(1, player.fullOrder().first())
    }

    @Test fun armedOrderClearedByAddMediaItems() {
        player.shuffleModeEnabled = true
        player.setMediaItems(items, 0, 0)
        player.useOrderOnNextSet(idItemIds, intArrayOf(3, 0, 2, 1))
        player.addMediaItems(listOf(extra))
        player.setMediaItems(idItems, 1, 0)
        assertEquals(1, player.fullOrder().first())
    }

    @Test fun armedOrderSurvivesShuffleSwitchedOnJustBefore() {
        val exo = TestExoPlayerBuilder(context).setMediaSourceFactory(FakeMediaSourceFactory()).build()
        val p = ShufflingPlayer(exo, Random(3))
        p.shuffleModeEnabled = true
        p.useOrderOnNextSet(idItemIds, intArrayOf(3, 0, 2, 1))
        p.setMediaItems(idItems, 1, 0)
        ShadowLooper.idleMainLooper()
        // The current item is not first: the order guard must not "correct" the restored order.
        assertEquals(listOf(3, 0, 2, 1), p.fullOrder())
        assertEquals(1, p.currentMediaItemIndex)
        p.release()
    }

    private fun replaceKeepsOrder(keepsCurrent: Boolean, replacement: (MediaItem) -> MediaItem) {
        for (seed in 0 until 10) {
            for (index in listOf(4, 0, 7, 9)) {
                val p = shufflingPlayer(Random(seed))
                p.shuffleModeEnabled = true
                p.setMediaItems(items, 4, 0)
                val before = p.fullOrder()
                val item = replacement(items[index])
                p.replaceMediaItem(index, item)
                ShadowLooper.idleMainLooper()
                assertEquals("seed $seed index $index", before, p.fullOrder())
                assertEquals("seed $seed index $index", item, p.getMediaItemAt(index))
                if (keepsCurrent || index != 4) assertEquals("seed $seed index $index", 4, p.currentMediaItemIndex)
                p.release()
            }
        }
    }

    @Test fun replaceKeepsShuffleOrderWithSameUri() = replaceKeepsOrder(keepsCurrent = true) { old ->
        old.buildUpon().setMediaMetadata(MediaMetadata.Builder().setTitle("edited").build()).build()
    }

    /**
     * ExoPlayer adds the new item and removes the old one here, which alone would give it a random position.
     * Replacing the current item that way moves playback on to the next item (ExoPlayer's removal rule).
     */
    @Test fun replaceKeepsShuffleOrderWithDifferentUri() = replaceKeepsOrder(keepsCurrent = false) { old ->
        MediaItem.fromUri("${old.localConfiguration!!.uri}-replaced")
    }
}
