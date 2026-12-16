package com.thelukez.lzmusic.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/** Custom session commands behind the notification buttons. */
object SessionCommands {
    const val CYCLE_PLAY_MODE = "lzmusic.CYCLE_PLAY_MODE"
    const val TOGGLE_FAVORITE = "lzmusic.TOGGLE_FAVORITE"
    const val SET_SLEEP_TIMER = "lzmusic.SET_SLEEP_TIMER"
    const val CANCEL_SLEEP_TIMER = "lzmusic.CANCEL_SLEEP_TIMER"
    const val MOVE_IN_PLAY_ORDER = "lzmusic.MOVE_IN_PLAY_ORDER"

    /** Argument of [SET_SLEEP_TIMER]: duration in ms, or [END_OF_TRACK] for the end of the current song. */
    const val ARG_DURATION_MS = "duration_ms"
    const val END_OF_TRACK = -1L

    /** Arguments of [MOVE_IN_PLAY_ORDER]: positions in the play order (0 is the first item), not player indices. */
    const val ARG_FROM_POSITION = "from_position"
    const val ARG_TO_POSITION = "to_position"

    val cyclePlayMode = SessionCommand(CYCLE_PLAY_MODE, Bundle.EMPTY)
    val toggleFavorite = SessionCommand(TOGGLE_FAVORITE, Bundle.EMPTY)
    val setSleepTimer = SessionCommand(SET_SLEEP_TIMER, Bundle.EMPTY)
    val cancelSleepTimer = SessionCommand(CANCEL_SLEEP_TIMER, Bundle.EMPTY)
    val moveInPlayOrder = SessionCommand(MOVE_IN_PLAY_ORDER, Bundle.EMPTY)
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

/** The sleep timer commands and the shuffled queue reorder are for the app's own UI only: not the notification, not other apps. */
fun canUseOwnUiCommands(
    isNotificationController: Boolean,
    controllerPackage: String,
    ownPackage: String,
): Boolean = !isNotificationController && controllerPackage == ownPackage
