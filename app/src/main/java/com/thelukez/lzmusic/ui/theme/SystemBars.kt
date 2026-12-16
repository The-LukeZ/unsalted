package com.thelukez.lzmusic.ui.theme

import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Which system bars sit over the player, which is dark in every theme. The player layer writes it, the activity's
 * system bar effect reads it, so the bar icons stay readable over the player in a light theme.
 */
@Stable
class PlayerBehindBars {
    /** The status bar is over the expanded player. */
    var statusBar by mutableStateOf(false)

    /** The navigation bar is over the player: expanded, or collapsed with the mini-player docked on it. */
    var navigationBar by mutableStateOf(false)
}

/** Null where nothing applies the bar style (previews and tests). */
val LocalPlayerBehindBars = staticCompositionLocalOf<PlayerBehindBars?> { null }

/** Dark icons, for a light bar: only a light theme with no player behind the bar. */
internal fun barIconsAreDark(darkTheme: Boolean, playerBehind: Boolean): Boolean = !darkTheme && !playerBehind

internal fun barStyle(darkTheme: Boolean, playerBehind: Boolean): SystemBarStyle =
    if (barIconsAreDark(darkTheme, playerBehind)) {
        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    } else {
        SystemBarStyle.dark(Color.TRANSPARENT)
    }
