package com.thelukez.unsalted.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import com.thelukez.unsalted.domain.playback.CycleIcon
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.cycleIcon
import kotlinx.coroutines.flow.StateFlow

/** Button names, passed in so [notificationButtons] needs no `Context`. */
data class ButtonLabels(
    val repeatOff: String,
    val repeatAll: String,
    val repeatOne: String,
    val shuffle: String,
    val addToFavorites: String,
    val removeFromFavorites: String,
)

/** Play-mode cycle button, then the heart; the system puts both after previous, play/pause and next. */
fun notificationButtons(mode: PlayMode, isFavorite: Boolean, labels: ButtonLabels): List<CommandButton> {
    val (cycleIcon, cycleName) = when (mode.cycleIcon()) {
        CycleIcon.RepeatOff -> CommandButton.ICON_REPEAT_OFF to labels.repeatOff
        CycleIcon.RepeatAll -> CommandButton.ICON_REPEAT_ALL to labels.repeatAll
        CycleIcon.RepeatOne -> CommandButton.ICON_REPEAT_ONE to labels.repeatOne
        CycleIcon.Shuffle -> CommandButton.ICON_SHUFFLE_ON to labels.shuffle
    }
    val cycle = CommandButton.Builder(cycleIcon)
        .setSessionCommand(SessionCommands.cyclePlayMode)
        .setDisplayName(cycleName)
        .setSlots(CommandButton.SLOT_OVERFLOW)
        .build()
    val heartIcon = if (isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
    val heart = CommandButton.Builder(heartIcon)
        .setSessionCommand(SessionCommands.toggleFavorite)
        .setDisplayName(if (isFavorite) labels.removeFromFavorites else labels.addToFavorites)
        .setSlots(CommandButton.SLOT_OVERFLOW)
        .build()
    return listOf(cycle, heart)
}

/**
 * Whether the current song is a favorite, read from the favorites set held in memory. The set is looked up
 * when asked, so the heart for a new song is right in the same `onMediaItemTransition` that shows it, with no
 * async lookup that would first draw the previous song's heart. Non-library items are never favorites.
 */
class CurrentSongFavorite(private val favoriteIds: StateFlow<Set<Long>>) {
    private var songId: Long? = null

    val isFavorite: Boolean get() = songId?.let { it in favoriteIds.value } ?: false

    fun onMediaItemTransition(mediaItem: MediaItem?) {
        songId = mediaItem?.mediaId?.toLongOrNull()
    }
}

fun Player.playMode(): PlayMode = PlayMode(
    shuffle = shuffleModeEnabled,
    repeat = when (repeatMode) {
        Player.REPEAT_MODE_ALL -> RepeatMode.All
        Player.REPEAT_MODE_ONE -> RepeatMode.One
        else -> RepeatMode.Off
    },
)

fun Player.applyPlayMode(mode: PlayMode) {
    repeatMode = when (mode.repeat) {
        RepeatMode.Off -> Player.REPEAT_MODE_OFF
        RepeatMode.All -> Player.REPEAT_MODE_ALL
        RepeatMode.One -> Player.REPEAT_MODE_ONE
    }
    shuffleModeEnabled = mode.shuffle
}
