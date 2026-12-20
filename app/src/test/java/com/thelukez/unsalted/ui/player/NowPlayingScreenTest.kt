package com.thelukez.unsalted.ui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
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

    private val noActions = NowPlayingActions({}, {}, {}, {}, {}, {}, {})

    private fun show(
        fontScale: Float = 1f,
        nestedScrollConnection: NestedScrollConnection? = null,
        actions: NowPlayingActions = noActions,
    ) {
        val state = PlayerUiState(
            current = QueueItem(7, "Song", "Artist", "Album", 1, "artist", 180_000),
            isPlaying = true,
            durationMs = 180_000,
        )
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                UnsaltedTheme {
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
                        nestedScrollConnection = nestedScrollConnection,
                    )
                }
            }
        }
    }

    /**
     * A connection that takes every leftover downward drag, as the sheet does, and counts it. It does not
     * filter by input source (the real one ignores everything but [NestedScrollSource.UserInput]): the test
     * gestures are all user input, and the source rules are covered in SheetNestedScrollTest.
     */
    private class RecordingConnection : NestedScrollConnection {
        var pulled = 0f

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            pulled += available.y
            return available
        }
    }

    @Test fun downwardDragAnywhereReachesTheSheet() {
        val sheet = RecordingConnection()
        show(nestedScrollConnection = sheet)
        // The artwork sits above the title row with a 24 dp gap; aim at the middle of it.
        val titleTop = compose.onNodeWithText("Song").getBoundsInRoot().top
        val targets = listOf<Pair<String, () -> Unit>>(
            "title" to { compose.onNodeWithText("Song").performTouchInput { swipeDown() } },
            "artwork" to {
                compose.onRoot().performTouchInput {
                    val y = (titleTop - 24.dp - 150.dp).toPx()
                    swipeDown(startY = y, endY = y + 120.dp.toPx())
                }
            },
            "seek bar" to { compose.onNodeWithContentDescription("Seek bar").performTouchInput { swipeDown() } },
            "queue button" to { compose.onNodeWithText("Queue").performTouchInput { swipeDown() } },
        )
        for ((name, swipe) in targets) {
            sheet.pulled = 0f
            swipe()
            compose.waitForIdle()
            assertTrue("$name drag ${sheet.pulled}", sheet.pulled > 0f)
        }
    }

    // A shorter screen, so the content overflows at 2x font and really scrolls.
    @Config(qualifiers = "w412dp-h600dp")
    @Test fun largeFontScrollsBeforeTheSheet() {
        val sheet = RecordingConnection()
        show(fontScale = 2f, nestedScrollConnection = sheet)
        val column = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val scrollPx = { column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() }
        compose.onNodeWithText("Queue").performScrollTo()
        val scrolledBy = scrollPx()
        assertTrue("scrolled by $scrolledBy", scrolledBy > 8f)
        // A swipe shorter than the scroll offset only scrolls the content back up; the sheet stays put.
        compose.onNodeWithText("Queue").performTouchInput {
            val y = centerY
            swipeDown(startY = y, endY = y + scrolledBy / 2)
        }
        compose.waitForIdle()
        assertTrue("content scrolled back up", scrollPx() < scrolledBy)
        assertEquals(0f, sheet.pulled, 0f)
        // Keep going: the content reaches its top and the rest pulls the sheet.
        repeat(10) {
            if (sheet.pulled == 0f) {
                compose.onRoot().performTouchInput { swipeDown() }
                compose.waitForIdle()
            }
        }
        assertTrue("sheet drag ${sheet.pulled}", sheet.pulled > 0f)
    }

    // The seek bar only reacts to horizontal drags: a vertical one that starts on it must not seek.
    @Test fun verticalSwipeOnSeekBarDoesNotSeek() {
        val seeks = mutableListOf<Long>()
        show(actions = noActions.copy(onSeekTo = { seeks += it }))
        compose.onNodeWithContentDescription("Seek bar").performTouchInput { swipeDown() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Seek bar").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertEquals(emptyList<Long>(), seeks)
    }

    // ...and a horizontal one is the slider's: it seeks and the sheet does not move.
    @Test fun horizontalSwipeOnSeekBarDoesNotMoveSheet() {
        val seeks = mutableListOf<Long>()
        val sheet = RecordingConnection()
        show(nestedScrollConnection = sheet, actions = noActions.copy(onSeekTo = { seeks += it }))
        compose.onNodeWithContentDescription("Seek bar").performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.7f, centerY))
        }
        compose.waitForIdle()
        assertEquals(1, seeks.size)
        assertEquals(0f, sheet.pulled, 0f)
        // Back the other way: seeks again, still no sheet.
        compose.onNodeWithContentDescription("Seek bar").performTouchInput {
            swipe(Offset(width * 0.7f, centerY), Offset(width * 0.3f, centerY))
        }
        compose.waitForIdle()
        assertEquals(2, seeks.size)
        assertEquals(0f, sheet.pulled, 0f)
    }

    // A wide, short window (a phone on its side): every control is on screen, none cut off.
    @Config(qualifiers = "w800dp-h360dp")
    @Test fun landscapeLayoutShowsAllControls() {
        show()
        val labels = controls + listOf("Collapse", "More options", "Add to favorites", "Seek bar", "Queue")
        for (label in labels) {
            val node =
                if (label == "Queue") compose.onNodeWithText(label) else compose.onNodeWithContentDescription(label)
            node.assertIsDisplayed()
        }
        val root = compose.onRoot().getBoundsInRoot()
        val artwork = compose.onNodeWithTag(ARTWORK_TAG).getBoundsInRoot()
        val play = compose.onNodeWithContentDescription("Pause").getBoundsInRoot()
        // The artwork column is on the left, the controls in the column beside it.
        assertTrue("artwork ${artwork.right}, play ${play.left}", artwork.right <= play.left)
        assertTrue(play.bottom <= root.bottom)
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

    @Config(qualifiers = "w600dp-h500dp")
    @Test fun landscapeArtworkAtMostHalfWidth() {
        show()
        val artwork = compose.onNodeWithTag(ARTWORK_TAG).getBoundsInRoot()
        val width = artwork.right - artwork.left
        assertTrue("artwork $width wide in 600 dp", width <= 300.dp)
        // A normal phone in landscape is not shrunk: the height still sets the size.
        assertTrue("artwork $width wide", width >= 200.dp)
    }

    @Config(qualifiers = "w800dp-h360dp")
    @Test fun landscapeArtworkOnAWidePhoneKeepsTheHeightSize() {
        show()
        val artwork = compose.onNodeWithTag(ARTWORK_TAG).getBoundsInRoot()
        // 360 dp high minus the 16 dp margin on both sides.
        assertEquals(328f, (artwork.right - artwork.left).value, 1f)
    }

    // A shorter screen, so the content overflows at 2x font and really scrolls.
    @Config(qualifiers = "w412dp-h600dp")
    @Test fun artworkDoesNotBlockScrollAtLargeFont() {
        show(fontScale = 2f)
        val column = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val scrollPx = { column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() }
        assertEquals(0f, scrollPx(), 0f)
        compose.onNodeWithTag(ARTWORK_TAG).performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertTrue("scrolled by ${scrollPx()}", scrollPx() > 8f)
    }

    private fun showSheet(onEqualizer: () -> Unit = {}) {
        compose.setContent {
            UnsaltedTheme {
                NowPlayingSheet(
                    onEqualizer = onEqualizer,
                    onSleepTimer = {},
                    onAddToPlaylist = {},
                    onEditTags = null,
                    onGoToAlbum = {},
                    onGoToArtist = {},
                    onShare = {},
                    showClearQueue = true,
                    onClearQueue = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test fun sheetRowsHaveButtonRole() {
        showSheet()
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        val labels = listOf(
            "Equalizer",
            "Sleep timer",
            "Add to playlist",
            "Go to album",
            "Go to artist",
            "Share",
            "Clear queued songs",
        )
        for (label in labels) {
            compose.onNodeWithText(label).assert(button)
        }
    }

    @Test fun sheetRowRunsItsActionAfterTheExitAnimation() {
        var ran = 0
        showSheet(onEqualizer = { ran++ })
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Equalizer").performClick()
        compose.mainClock.advanceTimeByFrame()
        // The sheet is still sliding out; the action waits for it.
        assertEquals(0, ran)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, ran)
    }

    @Test fun queueButtonReachableAtLargeFont() {
        show(fontScale = 2f)
        compose.onNodeWithText("Queue").performScrollTo().assertIsDisplayed().assertHasClickAction()
    }
}
