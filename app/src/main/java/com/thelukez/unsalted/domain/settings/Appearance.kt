package com.thelukez.unsalted.domain.settings

enum class ThemeMode { System, Light, Dark }

/** How the app looks. Player surfaces stay dark whatever the theme; see the OnDark colors. */
data class Appearance(
    val themeMode: ThemeMode = ThemeMode.Dark,
    val useWallpaperColors: Boolean = false,
)
