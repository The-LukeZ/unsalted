package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.domain.model.QueueItem
import com.thelukez.lzmusic.playback.QueueEntry
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** One row of the queue list: what it shows, what it offers to TalkBack and which edge carries the accent bar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class QueueRowTest {
    @get:Rule val compose = createComposeRule()

    private val item = QueueItem(3, "Song 3", "Artist", "Album", 1, "artist", 180_000)
    private var clicks = 0
    private var removes = 0
    private var primary = Color.Unspecified
    private var tertiary = Color.Unspecified

    private fun show(
        userQueued: Boolean = false,
        isCurrent: Boolean = false,
        isFavorite: Boolean = false,
        isDragging: Boolean = false,
        onMoveUp: (() -> Unit)? = null,
        onMoveDown: (() -> Unit)? = null,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ) {
        compose.setContent {
            LZMusicTheme {
                primary = MaterialTheme.colorScheme.primary
                tertiary = MaterialTheme.colorScheme.tertiary
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    Box(Modifier.width(360.dp).testTag("row")) {
                        QueueRow(
                            entry = QueueEntry(0, item, userQueued),
                            isCurrent = isCurrent,
                            isFavorite = isFavorite,
                            isDragging = isDragging,
                            onClick = { clicks++ },
                            onRemove = { removes++ },
                            onMoveUp = onMoveUp,
                            onMoveDown = onMoveDown,
                            dragHandle = { DragHandleStub() },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun DragHandleStub() {
        Box(Modifier.testTag("handle"))
    }

    // Under a loaded full-suite run the first capture can be the window's blank backdrop (uniform #FAFAFA),
    // taken before the row's first frame reached the screen; wait for a real frame.
    private fun image(): PixelMap {
        var pixels: PixelMap
        var attempts = 0
        do {
            compose.waitForIdle()
            pixels = compose.onNodeWithTag("row").captureToImage().toPixelMap()
            // Compared with a tolerance: the pixel's float color is not bit-equal to Color(0xFFFAFAFA).
            val blank = pixels.near(pixels.width / 2, pixels.height / 2, Color(0xFFFAFAFA))
            if (blank) {
                // A blank window gets no new frame by itself: ask for one, then give the renderer time.
                compose.mainClock.advanceTimeByFrame()
                Thread.sleep(100)
            }
        } while (blank && ++attempts < 30)
        return pixels
    }

    private fun PixelMap.near(x: Int, y: Int, color: Color): Boolean {
        val c = this[x, y]
        return listOf(c.red - color.red, c.green - color.green, c.blue - color.blue).all { abs(it) < 0.02f }
    }

    private fun PixelMap.describe(x: Int, y: Int) =
        "pixel($x,$y)=${this[x, y]} centre=${this[width / 2, height / 2]} in ${width}x$height, primary=$primary"

    private fun customActionLabels(): List<String> =
        compose.onNodeWithText("Song 3").fetchSemanticsNode().config
            .getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    @Test fun showsTitleAndArtist() {
        show()
        compose.onNodeWithText("Song 3").assertIsDisplayed()
        compose.onNodeWithText("Artist").assertIsDisplayed()
    }

    @Test fun clickPlaysTheRow() {
        show()
        compose.onNodeWithText("Song 3").performClick()
        assertEquals(1, clicks)
        assertEquals(0, removes)
    }

    @Test fun queuedRowShowsTheQueuedIcon() {
        show(userQueued = true)
        compose.onNodeWithContentDescription("Queued").assertIsDisplayed()
    }

    @Test fun plainRowHasNoQueuedIcon() {
        show()
        compose.onNodeWithContentDescription("Queued").assertDoesNotExist()
    }

    @Test fun favoriteRowShowsTheHeart() {
        show(isFavorite = true)
        compose.onNodeWithContentDescription("Favorite").assertIsDisplayed()
    }

    @Test fun plainRowShowsNoHeart() {
        show()
        compose.onNodeWithContentDescription("Favorite").assertDoesNotExist()
    }

    @Test fun removeIsAlwaysOfferedMovesOnlyWhereTheyApply() {
        show(onMoveUp = { }, onMoveDown = null)
        val labels = customActionLabels()
        assertTrue(labels.toString(), "Remove from queue" in labels)
        assertTrue(labels.toString(), "Move up" in labels)
        assertFalse(labels.toString(), "Move down" in labels)
    }

    @Test fun accessibilityActionsRunTheCallbacks() {
        var up = 0
        var down = 0
        show(onMoveUp = { up++ }, onMoveDown = { down++ })
        val actions = compose.onNodeWithText("Song 3").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val handled = compose.runOnUiThread {
            listOf("Move up", "Move down", "Remove from queue").map { label ->
                actions.first { it.label == label }.action()
            }
        }
        assertEquals(listOf(true, true, true), handled)
        assertEquals(listOf(1, 1, 1), listOf(up, down, removes))
    }

    @Test fun swipingTheRowAwayRemovesIt() {
        show()
        compose.onNodeWithTag("row").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1, removes)
        assertEquals(0, clicks)
    }

    @Test fun aDraggedRowCannotBeSwipedAway() {
        show(isDragging = true)
        compose.onNodeWithTag("row").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(0, removes)
    }

    // The bar is 3 dp wide on the start edge: left in left-to-right text, right in right-to-left. The playing
    // row uses the same drawing with the primary color (QueueRowColorsTest); probed here on a queued row, because
    // the playing row's capture comes back blank in a full-suite run (Robolectric native graphics, order dependent).
    @Test fun accentBarIsOnTheLeftInLtr() {
        show(userQueued = true)
        val pixels = image()
        assertTrue(pixels.describe(1, pixels.height / 2), pixels.near(1, pixels.height / 2, tertiary))
        assertFalse(
            pixels.describe(pixels.width - 2, pixels.height / 2),
            pixels.near(pixels.width - 2, pixels.height / 2, tertiary),
        )
    }

    @Test fun accentBarIsOnTheRightInRtl() {
        show(userQueued = true, layoutDirection = LayoutDirection.Rtl)
        val pixels = image()
        assertTrue(
            pixels.describe(pixels.width - 2, pixels.height / 2),
            pixels.near(pixels.width - 2, pixels.height / 2, tertiary),
        )
        assertFalse(pixels.describe(1, pixels.height / 2), pixels.near(1, pixels.height / 2, tertiary))
    }

    @Test fun plainRowHasNoAccentBar() {
        show()
        val plain = image()
        assertFalse(plain.near(1, plain.height / 2, primary))
        assertFalse(plain.near(1, plain.height / 2, tertiary))
    }

    @Test fun draggedRowHasNoAccentBar() {
        show(isCurrent = true, isDragging = true)
        val pixels = image()
        assertFalse(pixels.near(1, pixels.height / 2, primary))
    }
}
