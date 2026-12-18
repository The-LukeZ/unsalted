package com.thelukez.unsalted.ui.player

import com.thelukez.unsalted.playback.SleepTimer

private const val MIN_CUSTOM_MINUTES = 1

/** A whole number of minutes from 1 to [SleepTimer.MAX_MINUTES] (surrounding spaces allowed), else null. */
fun parseCustomMinutes(text: String): Int? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || !trimmed.all { it in '0'..'9' }) return null
    return trimmed.toIntOrNull()?.takeIf { it in MIN_CUSTOM_MINUTES..SleepTimer.MAX_MINUTES }
}

/**
 * "m:ss" under an hour, "h:mm:ss" from an hour; negative input shows as zero. Rounded up to the second, so a
 * fresh 15 minute timer reads 15:00 and the display never shows 0:00 before the timer ends.
 */
fun formatRemaining(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) + 999) / 1000
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
