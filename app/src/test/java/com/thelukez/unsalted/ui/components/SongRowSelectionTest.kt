package com.thelukez.unsalted.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.thelukez.unsalted.testing.song
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Song row selection mode, and the extra options sheet rows. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SongRowSelectionTest {
    @get:Rule val compose = createComposeRule()

    private var plays = 0
    private var adds = 0
    private var selects = 0
    private var removes = 0
    private val selected = mutableStateOf(false)

    private fun setRow(selecting: Boolean, withSelect: Boolean = true, withRemove: Boolean = false) {
        compose.setContent {
            UnsaltedTheme {
                SongRow(
                    song = song(7, title = "Hold Me"),
                    onClick = { plays++ },
                    onAddToQueue = { adds++ },
                    modifier = Modifier.testTag("row"),
                    selection = if (selecting) {
                        RowSelection(selected.value) { selected.value = !selected.value }
                    } else {
                        null
                    },
                    onSelect = if (withSelect) ({ selects++ }) else null,
                    onRemoveFromPlaylist = if (withRemove) ({ removes++ }) else null,
                )
            }
        }
    }

    private fun sheetShown() = compose.onAllNodesWithText("Add to playlist").fetchSemanticsNodes().isNotEmpty()

    // The tag is on the swipe wrapper; the checkbox semantics are on the row inside it.
    private fun checkboxNode() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState))

    private fun toggleState() = checkboxNode().fetchSemanticsNode().config[SemanticsProperties.ToggleableState]

    @Test fun tapTogglesInsteadOfPlaying() {
        setRow(selecting = true)
        compose.onNodeWithTag("row").performClick()
        compose.waitForIdle()

        assertEquals(0, plays)
        assertEquals(ToggleableState.On, toggleState())
        compose.onNodeWithTag("row").performClick()
        compose.waitForIdle()
        assertEquals(ToggleableState.Off, toggleState())
    }

    @Test fun longPressTogglesAndOpensNoSheet() {
        setRow(selecting = true)
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        assertTrue(selected.value)
        assertFalse(sheetShown())
    }

    @Test fun swipeDoesNotAddToTheQueue() {
        setRow(selecting = true)
        compose.onNodeWithTag("row").performTouchInput { swipeRight() }
        compose.waitForIdle()

        assertEquals(0, adds)
    }

    @Test fun checkedStateIsAnnounced() {
        setRow(selecting = true)
        compose.onNodeWithTag("row").performClick()
        compose.waitForIdle()

        assertEquals("Selected", checkboxNode().fetchSemanticsNode().config[SemanticsProperties.StateDescription])
    }

    @Test fun rowOutsideSelectionModeHasNoToggleState() {
        setRow(selecting = false)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).assertCountEquals(0)
    }

    @Test fun sheetListsAddToPlaylistSelectAndRemoveInOrder() {
        setRow(selecting = false, withRemove = true)
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        val labels = listOf("Add to queue", "Add to playlist", "Select", "Remove from playlist", "Share")
        val tops = labels.map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
    }

    @Test fun sheetOmitsSelectAndRemoveWhenNotAvailable() {
        setRow(selecting = false, withSelect = false)
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onNodeWithText("Add to playlist").assertExists()
        compose.onAllNodesWithText("Select").assertCountEquals(0)
        compose.onAllNodesWithText("Remove from playlist").assertCountEquals(0)
    }

    @Test fun selectRowStartsSelectionAndClosesTheSheet() {
        setRow(selecting = false)
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Select").performClick()
        compose.waitForIdle()

        assertEquals(1, selects)
        assertFalse(sheetShown())
    }

    @Test fun removeRowRunsAndClosesTheSheet() {
        setRow(selecting = false, withRemove = true)
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Remove from playlist").performClick()
        compose.waitForIdle()

        assertEquals(1, removes)
        assertFalse(sheetShown())
    }

    // The playing marker is drawn on an unselected row in selection mode, so it is announced too.
    @Test fun playingRowAnnouncedInSelectionMode() {
        compose.setContent {
            UnsaltedTheme {
                CompositionLocalProvider(LocalNowPlaying provides mutableStateOf(NowPlayingMarker(7, true))) {
                    SongRow(
                        song = song(7, title = "Hold Me"),
                        onClick = {},
                        onAddToQueue = {},
                        selection = RowSelection(selected = false) {},
                    )
                }
            }
        }

        assertEquals(
            "Not selected, now playing",
            checkboxNode().fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
    }
}
