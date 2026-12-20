package com.thelukez.unsalted.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.testing.song
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
            UnsaltedTheme {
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

    @Test fun highlightPresentOnFirstFrame() {
        // No animation frame runs: whatever the row shows now is what the first frame shows.
        compose.mainClock.autoAdvance = false
        setRow(selection = null)
        val image = compose.onNode(hasStateDescription("Now playing")).captureToImage().toPixelMap()
        val tint = image[x4dp, image.height / 2]
        assertTrue("tint alpha ${tint.alpha}", tint.alpha > 0.1f)
    }

    /** Counts how often the composable it is applied to composes (the modifier is made again each time). */
    @Suppress("DEPRECATION")
    private fun Modifier.countCompositions(onCompose: () -> Unit): Modifier = composed {
        onCompose()
        Modifier
    }

    // Infinite animations run only while the test clock is under manual control.
    @Test fun barsAnimateInDrawPhaseOnly() {
        var compositions = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            UnsaltedTheme {
                PlayingIndicator(RowPlayback.Playing, Modifier.countCompositions { compositions++ })
            }
        }
        compose.mainClock.advanceTimeByFrame()
        val settled = compositions
        assertTrue("composed at least once", settled >= 1)
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        assertEquals("compositions over 30 frames", settled, compositions)
    }

    @Test fun barsStillMoveWhilePlaying() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            UnsaltedTheme { PlayingIndicator(RowPlayback.Playing, Modifier.testTag("bars"), color = Color.White) }
        }
        compose.mainClock.advanceTimeByFrame()
        val before = compose.onNodeWithTag("bars").captureToImage().toPixelMap()
        compose.mainClock.advanceTimeBy(250)
        val after = compose.onNodeWithTag("bars").captureToImage().toPixelMap()
        val differs = (0 until before.height).any { y ->
            (0 until before.width).any { x -> before[x, y] != after[x, y] }
        }
        assertTrue("bars drawn the same 250 ms apart", differs)
    }
}
