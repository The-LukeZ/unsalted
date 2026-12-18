package com.thelukez.unsalted.domain.playback

enum class RepeatMode { Off, All, One }

/** In-app repeat button order: Off, All, One, Off. */
fun RepeatMode.next(): RepeatMode = when (this) {
    RepeatMode.Off -> RepeatMode.All
    RepeatMode.All -> RepeatMode.One
    RepeatMode.One -> RepeatMode.Off
}

data class PlayMode(
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
)

enum class CycleIcon { RepeatOff, RepeatAll, RepeatOne, Shuffle }

/** Any shuffle-on mode shows the Shuffle icon, including combinations outside the cycle. */
fun PlayMode.cycleIcon(): CycleIcon = when {
    shuffle -> CycleIcon.Shuffle
    repeat == RepeatMode.Off -> CycleIcon.RepeatOff
    repeat == RepeatMode.All -> CycleIcon.RepeatAll
    else -> CycleIcon.RepeatOne
}

/** Cycle: Off, Repeat all, Repeat one, Shuffle (with repeat all), Off. Any other shuffle mode goes to Off. */
fun PlayMode.nextInCycle(): PlayMode = when {
    shuffle -> PlayMode()
    repeat == RepeatMode.Off -> PlayMode(false, RepeatMode.All)
    repeat == RepeatMode.All -> PlayMode(false, RepeatMode.One)
    else -> PlayMode(true, RepeatMode.All)
}
