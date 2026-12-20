package com.thelukez.unsalted.ui.player

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NowPlayingSheetTest {
    @get:Rule val compose = createComposeRule()

    /** Two taps while the sheet slides out must run one action, or Go to album would be pushed twice. */
    @Test fun twoTapsDuringTheHideAnimationRunOnlyOneAction() {
        var equalizer = 0
        var sleepTimer = 0
        var album = 0
        compose.setContent {
            UnsaltedTheme {
                NowPlayingSheet(
                    onEqualizer = { equalizer++ },
                    onSleepTimer = { sleepTimer++ },
                    onAddToPlaylist = null,
                    onEditTags = null,
                    onGoToAlbum = { album++ },
                    onGoToArtist = null,
                    onShare = {},
                    showClearQueue = false,
                    onClearQueue = {},
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()

        // The sheet is still composed after the first row ran: in the app the action removes it, so any further
        // tap is one that landed during the slide-out.
        compose.onNodeWithText("Go to album").performClick()
        compose.onNodeWithText("Go to album").performClick()
        compose.onNodeWithText("Equalizer").performClick()
        compose.waitForIdle()

        assertEquals(1, album)
        assertEquals(0, equalizer)
        assertEquals(0, sleepTimer)
    }
}
