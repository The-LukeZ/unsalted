package com.thelukez.lzmusic.playback

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.test.core.app.ApplicationProvider
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.playback.playOrder
import com.thelukez.lzmusic.testing.song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/** User-queue operations against a real [ShufflingPlayer] over ExoPlayer. */
@RunWith(RobolectricTestRunner::class)
class UserQueueTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val players = mutableListOf<ShufflingPlayer>()

    private fun newPlayer(seed: Int = 0) =
        ShufflingPlayer(TestExoPlayerBuilder(context).build(), Random(seed)).also { players += it }

    @After fun tearDown() = players.forEach { it.release() }

    private fun songs(vararg ids: Long): List<Song> = ids.map { song(it) }

    /** Song IDs from the current item on, following the play order (shuffle order when shuffled). */
    private fun Player.order(): List<Long> {
        val shuffle = shuffleModeEnabled
        return playOrder(currentMediaItemIndex) { currentTimeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, shuffle) }
            .map { getMediaItemAt(it).mediaId.toLong() }
    }

    private companion object {
        const val X = 1L
        const val D = 4L
        const val E = 5L
        const val F = 6L
        const val A = 10L
        const val B = 11L
        const val C = 12L
        const val G = 13L
        const val H = 14L
    }

    private fun Player.startWithX() = playKeepingUserQueue(songs(X, D, E, F), 0)

    @Test fun addToQueuePlaysAfterCurrentBeforeContext() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A))
        assertEquals(listOf(X, A, D, E, F), p.order())
    }

    @Test fun addToQueueKeepsTapOrder() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A))
        p.addToUserQueue(songs(B))
        assertEquals(listOf(X, A, B, D, E, F), p.order())
    }

    @Test fun tapKeepsUserQueueAfterNewCurrent() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A))
        p.addToUserQueue(songs(B))
        p.playKeepingUserQueue(songs(G, C, H), 1)
        assertEquals(listOf(C, A, B, H), p.order())
        assertEquals(listOf(G, C, A, B, H), (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId.toLong() })
    }

    @Test fun albumPlayKeepsUserQueueBeforeRestOfAlbum() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A))
        p.addToUserQueue(songs(B))
        p.playKeepingUserQueue(songs(21, 22, 23), 0)
        assertEquals(listOf(21L, A, B, 22L, 23L), p.order())
    }

    @Test fun albumShuffleKeepsUserQueueAfterShuffledStart() {
        for (seed in 0 until 20) {
            val p = newPlayer(seed)
            p.startWithX()
            p.addToUserQueue(songs(A))
            p.addToUserQueue(songs(B))
            p.shuffleModeEnabled = true
            val album = songs(21, 22, 23, 24, 25)
            p.playKeepingUserQueue(album, Random(seed).nextInt(album.size))
            val order = p.order()
            assertEquals("seed $seed", listOf(A, B), order.subList(1, 3))
            assertEquals("seed $seed", (listOf(A, B) + (21L..25L)).sorted(), order.sorted())
        }
    }

    @Test fun shuffledQueueAddsPlayAfterQueueThenShuffledContext() {
        for (seed in 0 until 20) {
            val p = newPlayer(seed)
            p.shuffleModeEnabled = true
            p.playKeepingUserQueue(songs(X, D, E, F, G, H), 0)
            p.addToUserQueue(songs(A))
            p.addToUserQueue(songs(B))
            p.addToUserQueue(songs(C))
            val order = p.order()
            assertEquals("seed $seed", listOf(X, A, B, C), order.take(4))
            assertEquals("seed $seed", listOf(X, D, E, F, G, H, A, B, C).sorted(), order.sorted())
        }
    }

    @Test fun shuffleTurnedOnKeepsUserQueueAfterCurrent() {
        for (seed in 0 until 20) {
            val p = newPlayer(seed)
            p.playKeepingUserQueue(songs(X, D, E, F, G, H), 0)
            p.addToUserQueue(songs(A))
            p.addToUserQueue(songs(B))
            p.shuffleModeEnabled = true
            val order = p.order()
            assertEquals("seed $seed", listOf(X, A, B), order.take(3))
            assertEquals("seed $seed", listOf(X, D, E, F, G, H, A, B).sorted(), order.sorted())
        }
    }

    @Test fun playedUserQueueItemIsNotCarriedOver() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A))
        p.seekToNextMediaItem()
        assertEquals(A.toString(), p.currentMediaItem!!.mediaId)
        p.playKeepingUserQueue(songs(G, C, H), 1)
        assertEquals(listOf(C, H), p.order())
    }

    @Test fun addToQueueOnEmptyPlayerStartsFirstSong() {
        val p = newPlayer()
        p.addToUserQueue(songs(A, B))
        assertEquals(A.toString(), p.currentMediaItem!!.mediaId)
        assertEquals(listOf(A, B), p.order())
    }

    @Test fun addAfterEmptyStartGoesBehindTheRestOfThatBatch() {
        val p = newPlayer()
        p.addToUserQueue(songs(A, B))
        p.addToUserQueue(songs(C))
        assertEquals(listOf(A, B, C), p.order())
    }

    private fun Player.ids(): List<Long> = (0 until mediaItemCount).map { getMediaItemAt(it).mediaId.toLong() }

    @Test fun clearUserQueueKeepsTheContextAndTheCurrentSong() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A, B))
        p.clearUserQueue()
        assertEquals(listOf(X, D, E, F), p.ids())
        assertEquals(X.toString(), p.currentMediaItem!!.mediaId)
        assertEquals(listOf(X, D, E, F), p.order())
    }

    @Test fun clearUserQueueNeverRemovesTheCurrentQueuedSong() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A, B, C))
        p.seekToNextMediaItem()
        p.clearUserQueue()
        assertEquals(A.toString(), p.currentMediaItem!!.mediaId)
        assertEquals(listOf(X, A, D, E, F), p.ids())
        assertEquals(listOf(A, D, E, F), p.order())
    }

    @Test fun clearUserQueueKeepsPlayingAndRepeatMode() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A, B))
        p.repeatMode = Player.REPEAT_MODE_ALL
        val playWhenReady = p.playWhenReady
        p.clearUserQueue()
        assertEquals(Player.REPEAT_MODE_ALL, p.repeatMode)
        assertEquals(playWhenReady, p.playWhenReady)
        assertEquals(X.toString(), p.currentMediaItem!!.mediaId)
    }

    @Test fun clearUserQueueKeepsTheShuffledContextOrder() {
        for (seed in 0 until 20) {
            val p = newPlayer(seed)
            p.shuffleModeEnabled = true
            p.playKeepingUserQueue(songs(X, D, E, F, G, H), 0)
            val contextOrder = p.order()
            p.addToUserQueue(songs(A, B, C))
            p.clearUserQueue()
            assertEquals("seed $seed", contextOrder, p.order())
            assertEquals("seed $seed", X.toString(), p.currentMediaItem!!.mediaId)
            assertEquals("seed $seed", listOf(X, D, E, F, G, H), p.ids())
        }
    }

    @Test fun clearUserQueueWithNothingQueuedChangesNothing() {
        val p = newPlayer()
        p.startWithX()
        p.clearUserQueue()
        assertEquals(listOf(X, D, E, F), p.ids())
        p.clearUserQueue()
        assertEquals(listOf(X, D, E, F), p.ids())
    }

    @Test fun clearUserQueueAlsoRemovesPlayedQueuedItemsBehindTheCurrentOne() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A, B))
        p.seekToNextMediaItem()
        p.seekToNextMediaItem()
        assertEquals(B.toString(), p.currentMediaItem!!.mediaId)
        p.clearUserQueue()
        assertEquals(B.toString(), p.currentMediaItem!!.mediaId)
        assertEquals(listOf(X, B, D, E, F), p.ids())
    }

    // A context song dragged into the middle of the queued songs must not end the queue: the queue is every
    // queued song still ahead of the current one, so "Add to queue" lands behind the last of them.

    @Test fun addToQueueGoesBehindQueuedSongsAfterAContextSongWasDraggedIntoTheQueue() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A, B))
        p.moveMediaItem(3, 2) // D between A and B
        assertEquals(listOf(X, A, D, B, E, F), p.order())
        p.addToUserQueue(songs(C))
        assertEquals(listOf(X, A, D, B, C, E, F), p.order())
    }

    @Test fun shuffledAddToQueueGoesBehindQueuedSongsAfterAContextSongWasDraggedIntoTheQueue() {
        for (seed in 0 until 20) {
            val p = newPlayer(seed)
            p.shuffleModeEnabled = true
            p.playKeepingUserQueue(songs(X, D, E, F, G, H), 0)
            p.addToUserQueue(songs(A, B))
            val context = p.order()[3]
            p.moveInPlayOrder(3, 2)
            assertEquals("seed $seed", listOf(X, A, context, B), p.order().take(4))
            p.addToUserQueue(songs(C))
            assertEquals("seed $seed", listOf(X, A, context, B, C), p.order().take(5))
        }
    }

    @Test fun tapKeepsQueuedSongsThatWereDraggedOutOfTheRun() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A, B))
        p.moveMediaItem(2, 5) // B to the very end, behind the context
        assertEquals(listOf(X, A, D, E, F, B), p.order())
        p.playKeepingUserQueue(songs(G, C, H), 1)
        assertEquals(listOf(C, A, B, H), p.order())
    }

    @Test fun shuffledTapKeepsQueuedSongsThatWereDraggedOutOfTheRun() {
        for (seed in 0 until 20) {
            val p = newPlayer(seed)
            p.shuffleModeEnabled = true
            p.playKeepingUserQueue(songs(X, D, E, F, G, H), 0)
            p.addToUserQueue(songs(A, B))
            p.moveInPlayOrder(2, p.order().size - 1) // B to the very end
            assertEquals("seed $seed", A, p.order()[1])
            assertEquals("seed $seed", B, p.order().last())
            p.playKeepingUserQueue(songs(21, 22, 23), 1)
            val order = p.order()
            assertEquals("seed $seed", 22L, order[0])
            assertEquals("seed $seed", listOf(A, B), order.subList(1, 3))
        }
    }

    @Test fun clearUserQueueStillRemovesQueuedSongsOutsideTheRun() {
        val p = newPlayer()
        p.startWithX()
        p.addToUserQueue(songs(A, B))
        p.moveMediaItem(2, 5)
        p.clearUserQueue()
        assertEquals(listOf(X, D, E, F), p.ids())
    }
}
