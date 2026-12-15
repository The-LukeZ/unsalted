package com.thelukez.lzmusic.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.testing.song
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The playing-song marker, and how a song row shows it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NowPlayingMarkerTest {
    @get:Rule val compose = createComposeRule()

    @Test fun playingSong() { assertEquals(RowPlayback.Playing, NowPlayingMarker(7, isPlaying = true).stateFor(7)) }

    @Test fun pausedSong() { assertEquals(RowPlayback.Paused, NowPlayingMarker(7, isPlaying = false).stateFor(7)) }

    @Test fun otherSong() { assertEquals(RowPlayback.None, NowPlayingMarker(7, isPlaying = true).stateFor(8)) }

    @Test fun noRowStateForUnknownSong() { assertEquals(RowPlayback.None, NowPlayingMarker(null, true).stateFor(7)) }

    private fun hasStateDescription(text: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)

    private var secondaryContainer = Color.Unspecified
    private var x4dp = 0

    private fun setRow(selection: RowSelection?) {
        compose.setContent {
            LZMusicTheme {
                secondaryContainer = MaterialTheme.colorScheme.secondaryContainer
                x4dp = with(LocalDensity.current) { 4.dp.roundToPx() }
                CompositionLocalProvider(LocalNowPlaying provides mutableStateOf(NowPlayingMarker(7, true))) {
                    SongRow(
                        song = song(7, title = "Hold Me"),
                        onClick = {},
                        onAddToQueue = {},
                        modifier = Modifier.testTag("row"),
                        selection = selection,
                    )
                }
            }
        }
    }

    @Test fun playingRowAnnouncesState() {
        setRow(selection = null)
        compose.onNode(hasStateDescription("Now playing")).assertExists()
    }

    @Test fun selectionBackgroundWinsOverPlayingTint() {
        setRow(selection = RowSelection(selected = true) {})
        compose.onNode(hasStateDescription("Selected")).assertExists()
        compose.onNode(hasStateDescription("Now playing")).assertDoesNotExist()

        val image = compose.onNode(hasStateDescription("Selected")).captureToImage().toPixelMap()
        assertEquals(secondaryContainer, image[x4dp, image.height / 2])
    }
}
