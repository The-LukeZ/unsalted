package com.thelukez.lzmusic

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.data.artwork.ArtworkVersions
import com.thelukez.lzmusic.data.repository.SettingsRepository
import com.thelukez.lzmusic.domain.settings.ThemeMode
import com.thelukez.lzmusic.ui.LZMusicApp
import com.thelukez.lzmusic.ui.components.LocalArtworkVersions
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import com.thelukez.lzmusic.playback.PlayerConnection
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var playerConnection: PlayerConnection

    @Inject lateinit var artworkVersions: ArtworkVersions

    @Inject lateinit var settings: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(playerConnection)
        setContent {
            AppearanceGate(settings) {
                CompositionLocalProvider(LocalArtworkVersions provides artworkVersions.versions) {
                    LZMusicApp()
                }
            }
        }
    }
}

/**
 * Draws [content] under the stored theme. Draws nothing until the appearance is read (DataStore is local, so
 * that is a few ms), so a light-theme user never sees a dark frame first.
 */
@Composable
internal fun AppearanceGate(settings: SettingsRepository, content: @Composable () -> Unit) {
    val appearance by settings.appearance.collectAsStateWithLifecycle(initialValue = null)
    val current = appearance ?: return
    val darkTheme = when (current.themeMode) {
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
        ThemeMode.System -> isSystemInDarkTheme()
    }
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, darkTheme) {
        // The app is dark-first: Dark is the default, and the player surfaces stay dark in a light theme.
        // Bar icons follow the theme: light icons on dark, dark icons on light.
        val barStyle = if (darkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        activity?.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
    }
    LZMusicTheme(darkTheme = darkTheme, dynamicColor = current.useWallpaperColors, content = content)
}
