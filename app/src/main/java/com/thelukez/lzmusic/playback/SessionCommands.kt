package com.thelukez.lzmusic.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/** Custom session commands behind the notification buttons. */
object SessionCommands {
    const val CYCLE_PLAY_MODE = "lzmusic.CYCLE_PLAY_MODE"
    const val TOGGLE_FAVORITE = "lzmusic.TOGGLE_FAVORITE"

    val cyclePlayMode = SessionCommand(CYCLE_PLAY_MODE, Bundle.EMPTY)
    val toggleFavorite = SessionCommand(TOGGLE_FAVORITE, Bundle.EMPTY)
}
