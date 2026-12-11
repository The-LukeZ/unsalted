package com.thelukez.lzmusic.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/** Custom session commands behind the notification buttons. */
object SessionCommands {
    const val CYCLE_PLAY_MODE = "lzmusic.CYCLE_PLAY_MODE"
    const val TOGGLE_FAVORITE = "lzmusic.TOGGLE_FAVORITE"
    const val SET_SLEEP_TIMER = "lzmusic.SET_SLEEP_TIMER"
    const val CANCEL_SLEEP_TIMER = "lzmusic.CANCEL_SLEEP_TIMER"

    /** Argument of [SET_SLEEP_TIMER]: duration in ms, or [END_OF_TRACK] for the end of the current song. */
    const val ARG_DURATION_MS = "duration_ms"
    const val END_OF_TRACK = -1L

    val cyclePlayMode = SessionCommand(CYCLE_PLAY_MODE, Bundle.EMPTY)
    val toggleFavorite = SessionCommand(TOGGLE_FAVORITE, Bundle.EMPTY)
    val setSleepTimer = SessionCommand(SET_SLEEP_TIMER, Bundle.EMPTY)
    val cancelSleepTimer = SessionCommand(CANCEL_SLEEP_TIMER, Bundle.EMPTY)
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

/** The sleep timer is for the app's own UI only: not the notification, not other apps. */
fun canUseSleepTimerCommands(
    isNotificationController: Boolean,
    controllerPackage: String,
    ownPackage: String,
): Boolean = !isNotificationController && controllerPackage == ownPackage
