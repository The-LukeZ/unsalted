package com.thelukez.lzmusic.playback

import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import com.thelukez.lzmusic.domain.playback.CycleIcon
import com.thelukez.lzmusic.domain.playback.PlayMode
import com.thelukez.lzmusic.domain.playback.RepeatMode
import com.thelukez.lzmusic.domain.playback.cycleIcon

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
    val heart = CommandButton.Builder(if (isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
        .setSessionCommand(SessionCommands.toggleFavorite)
        .setDisplayName(if (isFavorite) labels.removeFromFavorites else labels.addToFavorites)
        .setSlots(CommandButton.SLOT_OVERFLOW)
        .build()
    return listOf(cycle, heart)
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
