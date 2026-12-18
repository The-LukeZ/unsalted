package com.thelukez.unsalted.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.nextInCycle
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class NotificationButtonsTest {
    private val labels = ButtonLabels(
        repeatOff = "Repeat off",
        repeatAll = "Repeat all",
        repeatOne = "Repeat one",
        shuffle = "Shuffle",
        addToFavorites = "Add to favorites",
        removeFromFavorites = "Remove from favorites",
    )

    @Test fun cycleButtonComesFirstAndMatchesMode() {
        val b = notificationButtons(PlayMode(true, RepeatMode.One), isFavorite = false, labels)
        assertEquals(CommandButton.ICON_SHUFFLE_ON, b[0].icon)
        assertEquals(SessionCommands.CYCLE_PLAY_MODE, b[0].sessionCommand!!.customAction)
    }

    @Test fun cycleIconFollowsEachMode() {
        fun icon(mode: PlayMode) = notificationButtons(mode, false, labels)[0].icon
        assertEquals(CommandButton.ICON_REPEAT_OFF, icon(PlayMode()))
        assertEquals(CommandButton.ICON_REPEAT_ALL, icon(PlayMode(false, RepeatMode.All)))
        assertEquals(CommandButton.ICON_REPEAT_ONE, icon(PlayMode(false, RepeatMode.One)))
        assertEquals(CommandButton.ICON_SHUFFLE_ON, icon(PlayMode(true, RepeatMode.All)))
    }

    @Test fun cycleButtonNamesMatchMode() {
        fun name(mode: PlayMode) = notificationButtons(mode, false, labels)[0].displayName.toString()
        assertEquals("Repeat off", name(PlayMode()))
        assertEquals("Repeat all", name(PlayMode(false, RepeatMode.All)))
        assertEquals("Repeat one", name(PlayMode(false, RepeatMode.One)))
        assertEquals("Shuffle", name(PlayMode(true, RepeatMode.Off)))
    }

    @Test fun heartReflectsFavorite() {
        assertEquals(CommandButton.ICON_HEART_FILLED, notificationButtons(PlayMode(), true, labels)[1].icon)
        assertEquals(CommandButton.ICON_HEART_UNFILLED, notificationButtons(PlayMode(), false, labels)[1].icon)
        assertEquals("Remove from favorites", notificationButtons(PlayMode(), true, labels)[1].displayName.toString())
        assertEquals("Add to favorites", notificationButtons(PlayMode(), false, labels)[1].displayName.toString())
        assertEquals(
            SessionCommands.TOGGLE_FAVORITE,
            notificationButtons(PlayMode(), false, labels)[1].sessionCommand!!.customAction,
        )
    }

    @Test fun bothButtonsGoToTheOverflowSlot() {
        val b = notificationButtons(PlayMode(), false, labels)
        assertEquals(2, b.size)
        b.forEach { assertEquals(listOf(CommandButton.SLOT_OVERFLOW), it.slots.asList()) }
    }

    @Test fun playerModeRoundTripsThroughPlayMode() {
        val player = TestExoPlayerBuilder(ApplicationProvider.getApplicationContext<Context>()).build()
        try {
            var mode = PlayMode()
            repeat(5) {
                player.applyPlayMode(mode)
                assertEquals(mode, player.playMode())
                mode = mode.nextInCycle()
            }
            player.applyPlayMode(PlayMode(false, RepeatMode.One))
            assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
            player.applyPlayMode(PlayMode(true, RepeatMode.All))
            assertEquals(true, player.shuffleModeEnabled)
            assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        } finally {
            player.release()
        }
    }

    @Test fun turningShuffleOnThroughTheCycleKeepsTheUserQueueInFront() {
        val items = (0 until 8).map { MediaItem.fromUri("file:///m/$it") }
        val queued = (1..2).map { MediaItem.fromUri("file:///m/q$it").asUserQueueItem() }
        for (seed in 0 until 10) {
            val player = ShufflingPlayer(
                TestExoPlayerBuilder(ApplicationProvider.getApplicationContext<Context>()).build(),
                Random(seed),
            )
            player.setMediaItems(items, 3, 0)
            player.addMediaItems(4, queued)
            player.applyPlayMode(PlayMode(false, RepeatMode.One).nextInCycle())
            assertEquals("seed $seed", true, player.shuffleModeEnabled)
            assertEquals("seed $seed", listOf(4, 5), player.userQueueIndices())
            player.release()
        }
    }

    @Test fun heartStateForNewSongIsReadySynchronously() {
        val favoriteIds = MutableStateFlow(setOf(2L))
        val current = CurrentSongFavorite(favoriteIds)
        current.onMediaItemTransition(MediaItem.Builder().setMediaId("1").build())
        assertEquals(
            CommandButton.ICON_HEART_UNFILLED,
            notificationButtons(PlayMode(), current.isFavorite, labels)[1].icon,
        )
        // The next song is a favorite: the very next button build shows it, with no lookup in between.
        current.onMediaItemTransition(MediaItem.Builder().setMediaId("2").build())
        assertEquals(
            CommandButton.ICON_HEART_FILLED,
            notificationButtons(PlayMode(), current.isFavorite, labels)[1].icon,
        )
    }

    @Test fun heartFollowsFavoriteChangesOfTheCurrentSong() {
        val favoriteIds = MutableStateFlow(emptySet<Long>())
        val current = CurrentSongFavorite(favoriteIds)
        current.onMediaItemTransition(MediaItem.Builder().setMediaId("5").build())
        assertEquals(false, current.isFavorite)
        favoriteIds.value = setOf(5L)
        assertEquals(true, current.isFavorite)
    }

    @Test fun noCurrentOrNonLibrarySongIsNotFavorite() {
        val current = CurrentSongFavorite(MutableStateFlow(setOf(1L)))
        assertEquals(false, current.isFavorite)
        current.onMediaItemTransition(MediaItem.Builder().setMediaId("not-a-number").build())
        assertEquals(false, current.isFavorite)
        current.onMediaItemTransition(null)
        assertEquals(false, current.isFavorite)
    }
}
