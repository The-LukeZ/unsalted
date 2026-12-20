package com.thelukez.unsalted.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NowPlayingLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun widerThanTallIsLandscape() {
        assertTrue(isLandscapeLayout(800.dp, 360.dp))
    }

    @Test
    fun tallerThanWideIsPortrait() {
        assertFalse(isLandscapeLayout(360.dp, 800.dp))
    }

    @Test
    fun squareIsPortrait() {
        assertFalse(isLandscapeLayout(500.dp, 500.dp))
    }

    @Test
    fun landscapeArtworkIsAsHighAsTheScreenOnAWidePhone() {
        assertEquals(360.dp, landscapeArtworkSide(800.dp, 360.dp))
    }

    @Test
    fun landscapeArtworkIsCappedAtHalfTheWidth() {
        assertEquals(300.dp, landscapeArtworkSide(600.dp, 500.dp))
    }

    // Split screen: the controls column is about 200 dp wide. The bar keeps 48 dp buttons and scrolls instead.
    @Config(qualifiers = "w480dp-h320dp")
    @Test fun controlsAtLeast48dpInNarrowLandscape() {
        val state = PlayerUiState(
            current = QueueItem(7, "Song", "Artist", "Album", 1, "artist", 180_000),
            isPlaying = true,
            durationMs = 180_000,
        )
        var density = 1f
        compose.setContent {
            density = LocalDensity.current.density
            UnsaltedTheme {
                NowPlayingScreen(
                    state = state,
                    backgroundColor = Color.DarkGray,
                    positionMs = { 0L },
                    sleepRemainingMs = { null },
                    actions = NowPlayingActions({}, {}, {}, {}, {}, {}, {}),
                    onCollapse = {},
                    onOpenQueue = {},
                    onOpenSheet = {},
                    onOpenSleepTimer = {},
                )
            }
        }
        for (label in listOf("Shuffle", "Previous", "Pause", "Next", "Repeat off")) {
            // The layout size, not getBoundsInRoot: that one is cut to the visible part of the scrolling bar.
            val size = compose.onNodeWithContentDescription(label).assertHasClickAction().fetchSemanticsNode().size
            val minPx = 48 * density
            assertTrue("$label ${size.width / density} dp wide", size.width >= minPx - 1)
            assertTrue("$label ${size.height / density} dp high", size.height >= minPx - 1)
        }
    }
}
