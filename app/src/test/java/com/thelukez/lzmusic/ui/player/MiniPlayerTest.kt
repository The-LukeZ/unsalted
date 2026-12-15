package com.thelukez.lzmusic.ui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.domain.model.QueueItem
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Mini-player size: bar height and play/pause button size. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MiniPlayerTest {
    @get:Rule val compose = createComposeRule()

    @Before fun setUp() {
        val state = PlayerUiState(
            current = QueueItem(7, "Song", "Artist", "Album", 1, "artist", 180_000),
            isPlaying = true,
            durationMs = 180_000,
        )
        compose.setContent {
            LZMusicTheme {
                MiniPlayer(
                    state = state,
                    backgroundColor = Color.DarkGray,
                    positionMs = { 0L },
                    onTogglePlayPause = {},
                    onClick = {},
                    modifier = Modifier.testTag("mini"),
                )
            }
        }
    }

    @Test fun barIs72dpHigh() {
        compose.onNodeWithTag("mini").assertHeightIsEqualTo(72.dp)
    }

    @Test fun playPauseIsAWideBlockLikeNowPlaying() {
        compose.onNodeWithContentDescription("Pause").assertHeightIsEqualTo(56.dp).assertWidthIsEqualTo(72.dp)
    }
}
