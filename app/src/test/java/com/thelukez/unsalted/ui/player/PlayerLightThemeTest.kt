package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.ui.components.SongArtworkImage
import com.thelukez.unsalted.ui.theme.Background
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import com.thelukez.unsalted.ui.theme.OnDark
import com.thelukez.unsalted.ui.theme.OnDarkVariant
import com.thelukez.unsalted.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player surfaces stay dark whatever the theme: these run them under the light theme. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class PlayerLightThemeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun gradientColorsEndInTheFixedDarkBackground() {
        val colors = playerGradientColors(Color(0xFF3A2A20))
        assertEquals(Color(0xFF3A2A20), colors.first())
        assertEquals(Background, colors.last())
    }

    @Test fun gradientEndIsDarkWithReadableText() {
        val end = playerGradientColors(Color(0xFF3A2A20)).last()
        assertTrue("luminance ${end.luminance()}", end.luminance() < 0.2f)
        assertTrue(contrastRatio(OnDark, end) >= 4.5)
        assertTrue(contrastRatio(OnDarkVariant, end) >= 4.5)
    }

    @Test fun activeAccentIsReadableOnTheDarkPlayer() {
        assertTrue(contrastRatio(PlayerAccent, Background) >= 4.5)
        assertTrue(contrastRatio(PlayerAccent, Color(DEFAULT_PLAYER_BACKGROUND_ARGB)) >= 4.5)
    }

    @Test fun nowPlayingGradientEndsDarkInLightTheme() {
        val state = PlayerUiState(
            current = QueueItem(7, "Song", "Artist", "Album", 1, "artist", 180_000),
            isPlaying = true,
            durationMs = 180_000,
        )
        compose.setContent {
            UnsaltedTheme(darkTheme = false) {
                NowPlayingScreen(
                    state = state,
                    backgroundColor = Color(playerBackgroundArgb(0xFFFFFFFF.toInt())),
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
        val image = compose.onRoot().captureToImage().toPixelMap()
        // The bottom left corner holds no control: it shows the gradient's end.
        val bottom = image[2, image.height - 2]
        assertTrue("bottom luminance ${bottom.luminance()}", bottom.luminance() < 0.2f)
        assertTrue(contrastRatio(OnDark, bottom) >= 4.5)
        val top = image[2, 2]
        assertTrue("top luminance ${top.luminance()}", top.luminance() < 0.2f)
    }

    @Test fun artworkPlaceholderIsDarkInLightTheme() {
        compose.setContent {
            UnsaltedTheme(darkTheme = false) {
                SongArtworkImage(
                    songId = 7,
                    contentDescription = null,
                    darkPlaceholder = true,
                    modifier = Modifier.size(100.dp).testTag("art"),
                )
            }
        }
        val image = compose.onNodeWithTag("art").captureToImage().toPixelMap()
        val corner = image[2, 2]
        assertTrue("placeholder luminance ${corner.luminance()}", corner.luminance() < 0.2f)
    }

    @Test fun artworkPlaceholderFollowsTheThemeByDefault() {
        compose.setContent {
            UnsaltedTheme(darkTheme = false) {
                SongArtworkImage(songId = 7, contentDescription = null, modifier = Modifier.size(100.dp).testTag("art"))
            }
        }
        val corner = compose.onNodeWithTag("art").captureToImage().toPixelMap()[2, 2]
        assertTrue("placeholder luminance ${corner.luminance()}", corner.luminance() > 0.5f)
    }
}
