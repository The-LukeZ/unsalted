package com.thelukez.lzmusic

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.thelukez.lzmusic.data.artwork.ArtworkVersions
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(playerConnection)
        // The app is dark-first: keep system bar icons light regardless of the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            LZMusicTheme {
                CompositionLocalProvider(LocalArtworkVersions provides artworkVersions.versions) {
                    LZMusicApp()
                }
            }
        }
    }
}
