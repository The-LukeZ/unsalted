package com.thelukez.unsalted.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.playOrder

/** Queue in play order. Items that are not library songs are skipped; indices stay player indices. */
internal fun Player.queueEntries(): List<QueueEntry> {
    val timeline = currentTimeline
    if (timeline.isEmpty) return emptyList()
    val shuffle = shuffleModeEnabled
    return playOrder(timeline.getFirstWindowIndex(shuffle)) {
        timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, shuffle)
    }.mapNotNull { index ->
        val mediaItem = getMediaItemAt(index)
        mediaItem.toQueueItem()?.let { QueueEntry(index, it, mediaItem.isUserQueueItem) }
    }
}

internal fun Player.toPlayerState(): PlayerState {
    val item = currentMediaItem
    val current = item?.toQueueItem()
    return PlayerState(
        isConnected = true,
        current = current,
        currentIndex = if (item == null) -1 else currentMediaItemIndex,
        isPlaying = isPlaying,
        durationMs = duration.takeIf { it != C.TIME_UNSET } ?: current?.durationMs ?: 0L,
        playMode = PlayMode(shuffleModeEnabled, repeatMode.toRepeatMode()),
    )
}

internal fun Int.toRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ALL -> RepeatMode.All
    Player.REPEAT_MODE_ONE -> RepeatMode.One
    else -> RepeatMode.Off
}

internal fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
    RepeatMode.Off -> Player.REPEAT_MODE_OFF
    RepeatMode.All -> Player.REPEAT_MODE_ALL
    RepeatMode.One -> Player.REPEAT_MODE_ONE
}
