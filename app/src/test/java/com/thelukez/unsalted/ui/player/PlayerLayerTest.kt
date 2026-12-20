package com.thelukez.unsalted.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.playback.PlayerState
import com.thelukez.unsalted.testing.FakeArtworkColorSource
import com.thelukez.unsalted.testing.FakeFavoritesRepository
import com.thelukez.unsalted.testing.FakePlayerConnection
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player layer as the app wires it: mini-player, Now Playing and the sheet state between them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class PlayerLayerTest {
    @get:Rule val compose = createComposeRule()

    private fun show() {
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
                PlayerLayer(onOpenAlbum = {}, onOpenArtist = {}, viewModel = viewModel)
            }
        }
    }

    private fun isNowPlayingShown() =
        compose.onAllNodesWithContentDescription("Collapse").fetchSemanticsNodes().isNotEmpty()

    private fun openNowPlaying() {
        compose.onNodeWithText("Song").performClick()
        compose.waitForIdle()
    }

    /** A drag down the whole screen that is still held at the end: Now Playing leaves composition under the finger. */
    private fun dragDownToTheClosedEndAndHold() {
        compose.onRoot().performTouchInput {
            down(Offset(width / 2f, height / 2f))
            repeat(20) { moveBy(Offset(0f, height / 16f), delayMillis = 16) }
        }
        compose.waitForIdle()
    }

    @Test fun startsCollapsedWithTheMiniPlayer() {
        show()
        compose.onNodeWithText("Song").assertExists()
        assertFalse(isNowPlayingShown())
    }

    @Test fun tapOnTheMiniPlayerOpensNowPlaying() {
        show()
        openNowPlaying()
        assertTrue(isNowPlayingShown())
    }

    // A drag that reaches the closed end while the finger is down hides Now Playing without any release. The
    // layer must then mark the sheet closed, or the next still pull up from the mini-player to half way is
    // nudged shut again instead of settling open (35 % opens it).
    @Test fun hidingNowPlayingMarksSheetClosed() {
        show()
        openNowPlaying()
        dragDownToTheClosedEndAndHold()
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertFalse(isNowPlayingShown())

        val travel = 915.dp - MiniPlayerHeight
        compose.onRoot().performTouchInput {
            val top = (travel + MiniPlayerHeight / 2).toPx()
            down(Offset(width / 2f, top))
            repeat(10) { moveBy(Offset(0f, -travel.toPx() / 2f / 10f), delayMillis = 16) }
            // Held still before letting go: the release reports no velocity.
            advanceEventTime(300)
            up()
        }
        compose.waitForIdle()
        assertTrue(isNowPlayingShown())
    }
}
