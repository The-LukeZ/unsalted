package com.thelukez.unsalted.ui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.playback.PlayerState
import com.thelukez.unsalted.testing.FakeArtworkColorSource
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import com.thelukez.unsalted.ui.theme.LocalPlayerBehindBars
import com.thelukez.unsalted.ui.theme.PlayerBehindBars
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Which system bars the player layer reports as being under it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class PlayerLayerBarsTest {
    @get:Rule val compose = createComposeRule()

    private fun show(behind: PlayerBehindBars? = null, bottomBarHeight: Dp = 0.dp) {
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
                CompositionLocalProvider(LocalPlayerBehindBars provides behind) {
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

    private fun openNowPlaying() {
        compose.onNodeWithText("Song").performClick()
        compose.waitForIdle()
    }

    // The player is dark in every theme: light bar icons over it, the theme's own style back after collapsing.
    @Test fun barIconsAreLightOverTheExpandedPlayerAndRestoredOnCollapse() {
        val behind = PlayerBehindBars()
        show(behind)
        assertFalse(behind.statusBar)

        openNowPlaying()
        assertTrue(behind.statusBar)
        assertTrue(behind.navigationBar)

        compose.onNodeWithContentDescription("Collapse").performClick()
        compose.waitForIdle()
        assertFalse(behind.statusBar)
    }

    @Test fun collapsedMiniPlayerDockedOnTheNavigationBarKeepsItsIconsLight() {
        val behind = PlayerBehindBars()
        show(behind)

        assertTrue(behind.navigationBar)
    }

    @Test fun collapsedMiniPlayerOverAScreenBottomBarLeavesTheNavigationBarToTheTheme() {
        val behind = PlayerBehindBars()
        show(behind, bottomBarHeight = 80.dp)

        assertFalse(behind.navigationBar)
    }
}
