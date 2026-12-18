package com.thelukez.unsalted.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/** Custom session commands behind the notification buttons. */
object SessionCommands {
    const val CYCLE_PLAY_MODE = "unsalted.CYCLE_PLAY_MODE"
    const val TOGGLE_FAVORITE = "unsalted.TOGGLE_FAVORITE"
    const val SET_SLEEP_TIMER = "unsalted.SET_SLEEP_TIMER"
    const val CANCEL_SLEEP_TIMER = "unsalted.CANCEL_SLEEP_TIMER"
    const val MOVE_IN_PLAY_ORDER = "unsalted.MOVE_IN_PLAY_ORDER"

    /** Argument of [SET_SLEEP_TIMER]: duration in ms, or [END_OF_TRACK] for the end of the current song. */
    const val ARG_DURATION_MS = "duration_ms"
    const val END_OF_TRACK = -1L

    /** Arguments of [MOVE_IN_PLAY_ORDER]: player media item indices (not positions in the play order). */
    const val ARG_FROM_INDEX = "from_index"
    const val ARG_TO_INDEX = "to_index"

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

/**
 * The sleep timer commands and the shuffled queue reorder are for the app's own UI only: not the notification, not
 * other apps.
 */
fun canUseOwnUiCommands(
    isNotificationController: Boolean,
    controllerPackage: String,
    ownPackage: String,
): Boolean = !isNotificationController && controllerPackage == ownPackage
