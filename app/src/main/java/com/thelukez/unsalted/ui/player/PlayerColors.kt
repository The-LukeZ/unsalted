package com.thelukez.unsalted.ui.player

import androidx.compose.ui.graphics.Color
import com.thelukez.unsalted.ui.theme.Background
import com.thelukez.unsalted.ui.theme.Coral

/**
 * The accent of an active control on the player (favorite heart, shuffle, repeat). The dark theme's
 * primary, fixed: the light theme's primary is too dark to read on the always-dark player.
 */
internal val PlayerAccent = Coral

/**
 * The Now Playing gradient: the album color at the top fading into the fixed dark [Background], whatever
 * the theme, so [com.thelukez.unsalted.ui.theme.OnDark] text stays readable at the bottom too.
 * [albumColor] is already darkened by [playerBackgroundArgb].
 */
internal fun playerGradientColors(albumColor: Color): List<Color> = listOf(albumColor, Background)
