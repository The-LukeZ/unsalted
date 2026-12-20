package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.playback.PlayerState
import com.thelukez.unsalted.testing.FakeArtworkColorSource
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The player layer fills the screen above the navigation host, but only the player itself is its own: a touch
 * outside the mini-player must reach the screen below (the Library tabs and lists were dead with a song loaded).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class PlayerLayerTouchTest {
    @get:Rule val compose = createComposeRule()

    private var belowClicks = 0

    private fun show(bottomBarHeight: Dp = 0.dp) {
        val conn = FakePlayerConnection()
        conn.stateFlow.value = PlayerState(
            isConnected = true,
            current = QueueItem(7, "Song", "Artist", "Album", 1, "artist", 180_000),
            currentIndex = 0,
            durationMs = 180_000,
        )
        val viewModel = PlayerViewModel(conn, FakeFavoritesRepository(), FakeArtworkColorSource()) { 0L }
        compose.setContent {
            UnsaltedTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().testTag("below").pointerInput(Unit) { detectTapGestures { belowClicks++ } })
                    PlayerLayer(
                        onOpenAlbum = {},
                        onOpenArtist = {},
                        bottomBarHeight = bottomBarHeight,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }

    private fun isNowPlayingShown() =
        compose.onAllNodesWithContentDescription("Collapse").fetchSemanticsNodes().isNotEmpty()

    @Test fun collapsedTouchOutsideTheMiniPlayerReachesTheScreenBelow() {
        show()
        compose.onNodeWithTag("below").performTouchInput { click(Offset(width / 2f, 40f)) }
        compose.waitForIdle()
        assertEquals(1, belowClicks)
    }

    // The Library tabs sit under the docked mini-player; the layer once covered them and left the tabs dead.
    @Test fun collapsedTouchOnTheBarUnderTheMiniPlayerReachesTheScreenBelow() {
        show(bottomBarHeight = 56.dp)
        compose.onNodeWithTag("below").performTouchInput { click(Offset(width / 2f, height - 28.dp.toPx())) }
        compose.waitForIdle()
        assertEquals(1, belowClicks)
    }

    @Test fun collapsedTouchOnTheMiniPlayerOpensNowPlayingAndNotTheScreenBelow() {
        show()
        compose.onNodeWithText("Song").performClick()
        compose.waitForIdle()
        assertTrue(isNowPlayingShown())
        assertEquals(0, belowClicks)
    }
}
