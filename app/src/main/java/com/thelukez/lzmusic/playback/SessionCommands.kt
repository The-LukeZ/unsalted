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

/**
 * Only our own UI, the system media notification and system-trusted controllers may use the custom
 * commands. Other apps can still play and pause but cannot change the play mode or write favorites.
 */
fun canUseCustomCommands(
    isNotificationController: Boolean,
    isTrusted: Boolean,
    controllerPackage: String,
    ownPackage: String,
): Boolean = isNotificationController || isTrusted || controllerPackage == ownPackage
