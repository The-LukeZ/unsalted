package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.domain.model.QueueItem
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Now Playing portrait layout: controls low, Queue last and compact, artwork pushed down a bit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class NowPlayingScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun show(fontScale: Float = 1f, dragModifier: Modifier = Modifier) {
        val state = PlayerUiState(
            current = QueueItem(7, "Song", "Artist", "Album", 1, "artist", 180_000),
            isPlaying = true,
            durationMs = 180_000,
        )
        val actions = NowPlayingActions({}, {}, {}, {}, {}, {}, {})
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                LZMusicTheme {
                    NowPlayingScreen(
                        state = state,
                        backgroundColor = Color.DarkGray,
                        positionMs = { 0L },
                        sleepRemainingMs = { null },
                        actions = actions,
                        onCollapse = {},
                        onOpenQueue = {},
                        onOpenSheet = {},
                        onOpenSleepTimer = {},
                        dragModifier = dragModifier,
                    )
                }
            }
        }
    }

    @Test fun titleRowIsACollapseDragRegion() {
        var dragged = 0f
        show(
            dragModifier = Modifier.draggable(
                DraggableState { dragged += it },
                Orientation.Vertical,
            ),
        )
        compose.onNodeWithText("Song").performTouchInput { swipeDown() }
        assertTrue("title drag $dragged", dragged > 0f)
        dragged = 0f
        compose.onNodeWithText("Artist").performTouchInput { swipeDown() }
        assertTrue("artist drag $dragged", dragged > 0f)
    }

    @Test fun queueIsLastWithSmallGap() {
        show()
        val root = compose.onRoot().getBoundsInRoot()
        val queue = compose.onNodeWithText("Queue").getBoundsInRoot()
        val play = compose.onNodeWithContentDescription("Pause").getBoundsInRoot()
        assertTrue(play.bottom <= queue.top)
        // The system bar inset is 0 in Robolectric.
        assertTrue(root.bottom - queue.bottom <= 24.dp)
    }

    @Test fun seekBarSitsRightAboveTheControls() {
        show()
        val seek = compose.onNodeWithContentDescription("Seek bar").getBoundsInRoot()
        val play = compose.onNodeWithContentDescription("Pause").getBoundsInRoot()
        assertTrue(play.top - seek.bottom <= 48.dp)
    }

    @Test fun artworkIsPushedDown() {
        show()
        // The 412 dp wide frame gives a 364 dp artwork with a 24 dp gap under it; any extra space
        // between the top bar and the title means the artwork came down.
        val collapse = compose.onNodeWithContentDescription("Collapse").getBoundsInRoot()
        val title = compose.onNodeWithText("Song").getBoundsInRoot()
        assertTrue(title.top - collapse.bottom >= 364.dp + 24.dp + 24.dp)
    }

    @Test fun queueButtonIsCompact() {
        show()
        val root = compose.onRoot().getBoundsInRoot()
        val queue = compose.onNodeWithText("Queue").getBoundsInRoot()
        assertTrue(queue.right - queue.left < (root.right - root.left) / 2)
    }

    private val controls = listOf("Shuffle", "Previous", "Pause", "Next", "Repeat off")

    @Test fun playIsATallerBlockBetweenEqualSideSegments() {
        show()
        val sides = controls - "Pause"
        val sideWidth = compose.onNodeWithContentDescription("Previous").getBoundsInRoot().let { it.right - it.left }
        for (label in sides) {
            val node = compose.onNodeWithContentDescription(label)
                .assertHeightIsEqualTo(56.dp)
                .assertHasClickAction()
            // Weighted widths round to whole pixels, so neighbours can differ by one.
            val width = node.getBoundsInRoot().let { it.right - it.left }
            assertTrue("$label width $width", width >= sideWidth - 1.dp && width <= sideWidth + 1.dp)
        }
        val play = compose.onNodeWithContentDescription("Pause")
        play.assertHeightIsEqualTo(80.dp).assertHasClickAction()
        val playBounds = play.getBoundsInRoot()
        // About 5 % narrower than the mockup's 108 : 68, so Play does not look square.
        val ratio = (playBounds.right - playBounds.left) / sideWidth
        assertTrue("Play : side $ratio", ratio >= 1.44f && ratio <= 1.52f)
    }

    @Test fun controlSegmentsAreJoined() {
        show()
        val bounds = controls.map { compose.onNodeWithContentDescription(it).getBoundsInRoot() }
        // A thin gap between the outer pairs; Play touches Previous and Next.
        val expected = listOf(2.dp, 0.dp, 0.dp, 2.dp)
        bounds.zipWithNext().zip(expected).forEach { (pair, want) ->
            val gap = pair.second.left - pair.first.right
            assertTrue("gap $gap, want $want", gap >= want - 0.5.dp && gap <= want + 0.5.dp)
        }
    }

    @Test fun controlBarSpansTheWidthWithMargins() {
        show()
        val root = compose.onRoot().getBoundsInRoot()
        val shuffle = compose.onNodeWithContentDescription("Shuffle").getBoundsInRoot()
        val repeat = compose.onNodeWithContentDescription("Repeat off").getBoundsInRoot()
        for (margin in listOf(shuffle.left - root.left, root.right - repeat.right)) {
            assertTrue("margin $margin", margin >= 15.5.dp && margin <= 16.5.dp)
        }
    }

    @Test fun queueButtonReachableAtLargeFont() {
        show(fontScale = 2f)
        compose.onNodeWithText("Queue").performScrollTo().assertIsDisplayed().assertHasClickAction()
    }
}
