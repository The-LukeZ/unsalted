package com.thelukez.unsalted

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.unsalted.data.artwork.ArtworkVersions
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.domain.settings.ThemeMode
import com.thelukez.unsalted.playback.PlayerConnection
import com.thelukez.unsalted.ui.UnsaltedApp
import com.thelukez.unsalted.ui.components.LocalArtworkVersions
import com.thelukez.unsalted.ui.support.TipPromptHost
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import com.thelukez.unsalted.ui.theme.LocalPlayerBehindBars
import com.thelukez.unsalted.ui.theme.PlayerBehindBars
import com.thelukez.unsalted.ui.theme.barStyle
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
                    UnsaltedApp()
                    TipPromptHost(settings)
                }
            }
        }
    }
}

/**
 * Draws [content] under the stored theme. Draws nothing until the appearance is read (DataStore is local, so
 * that is a few ms). The window background (dark, see themes.xml) shows meanwhile, so a light-theme user sees a
 * short dark frame on every start and every recreation (rotation, system dark mode switch).
 */
@Composable
internal fun AppearanceGate(settings: SettingsRepository, content: @Composable () -> Unit) {
    val appearance by settings.appearance.collectAsStateWithLifecycle(initialValue = null)
    val behind = remember { PlayerBehindBars() }
    val current = appearance ?: return
    val darkTheme = when (current.themeMode) {
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
        ThemeMode.System -> isSystemInDarkTheme()
    }
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, darkTheme) {
        // The app is dark-first: Dark is the default, and the player surfaces stay dark in a light theme.
        // Bar icons follow the theme (light icons on dark, dark icons on light), except over the player.
        // snapshotFlow keeps the change of those flags out of composition.
        snapshotFlow { behind.statusBar to behind.navigationBar }.collect { (status, navigation) ->
            activity?.enableEdgeToEdge(
                statusBarStyle = barStyle(darkTheme, status),
                navigationBarStyle = barStyle(darkTheme, navigation),
            )
        }
    }
    CompositionLocalProvider(LocalPlayerBehindBars provides behind) {
        UnsaltedTheme(darkTheme = darkTheme, dynamicColor = current.useWallpaperColors, content = content)
    }
}
