package com.thelukez.unsalted.ui.theme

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

/** Which system bars have the dark player behind them, so their icons must be light. */
data class BarsOverPlayer(val statusBar: Boolean, val navigationBar: Boolean)

/**
 * The bars over the player. The queue follows the theme, so in a light theme it is light and covers both bars: their
 * icons must then be dark, as if no player were there. Otherwise the status bar is over the expanded player, and the
 * navigation bar is over it too, or under the docked mini-player ([dockCoversNavigationBar]).
 */
internal fun barsOverPlayer(
    expanded: Boolean,
    showQueue: Boolean,
    lightTheme: Boolean,
    dockCoversNavigationBar: Boolean,
): BarsOverPlayer =
    if (expanded && showQueue && lightTheme) {
        BarsOverPlayer(statusBar = false, navigationBar = false)
    } else {
        BarsOverPlayer(statusBar = expanded, navigationBar = expanded || dockCoversNavigationBar)
    }
