package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.playback.QueueEntry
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

private fun song(id: Long) = QueueItem(
    songId = id, title = "Song $id", artist = "Artist", album = "Album",
    albumId = 1, artistKey = "artist", durationMs = 180_000,
)

private fun entries(vararg ids: Long) = ids.mapIndexed { index, id -> QueueEntry(index, song(id)) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class QueueScreenTest {
    @get:Rule val compose = createComposeRule()

    private val moves = mutableListOf<Pair<Int, Int>>()
    private var state by mutableStateOf(QueueUiState(entries = entries(1, 2, 3), currentIndex = 0))

    private fun show(topInsets: WindowInsets = WindowInsets(0, 0, 0, 0), below: (@Composable () -> Unit)? = null) {
        compose.setContent {
            UnsaltedTheme {
                Box(Modifier.fillMaxSize()) {
                    below?.invoke()
                    QueueContent(
                        uiState = state,
                        onBack = {},
                        onPlay = {},
                        onMove = { from, to -> moves += from to to },
                        onRemove = {},
                        topInsets = topInsets,
                    )
                }
            }
        }
    }

    private fun SemanticsNodeInteraction.actionLabels(): List<String> =
        fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    private fun SemanticsNodeInteraction.runAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        compose.runOnUiThread { action.action() }
        compose.waitForIdle()
    }

    private fun titleTop(id: Long) = compose.onNodeWithText("Song $id").getBoundsInRoot().top

    @Test fun queueRowsHaveMoveActions() {
        show()
        val first = compose.onNodeWithText("Song 1").actionLabels()
        val middle = compose.onNodeWithText("Song 2").actionLabels()
        val last = compose.onNodeWithText("Song 3").actionLabels()
        assertTrue("first $first", "Move down" in first && "Move up" !in first)
        assertTrue("middle $middle", "Move down" in middle && "Move up" in middle)
        assertTrue("last $last", "Move up" in last && "Move down" !in last)
        assertTrue("remove stays", "Remove from queue" in middle)

        compose.onNodeWithText("Song 2").runAction("Move up")
        assertEquals(listOf(1 to 0), moves)
    }

    @Test fun moveDownReportsListPositions() {
        show()
        compose.onNodeWithText("Song 1").runAction("Move down")
        assertEquals(listOf(0 to 1), moves)
    }

    @Test fun droppedOrderStaysUntilThePlayerMatches() {
        show()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Song 1").runAction("Move down")
        // The player has not changed yet: the list keeps the moved order instead of snapping back.
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertTrue(titleTop(2) < titleTop(1))
        // The player catches up with the same order.
        state = QueueUiState(entries = entries(2, 1, 3), currentIndex = 1)
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertTrue(titleTop(2) < titleTop(1))
    }

    @Test fun movedOrderGivesWayWhenThePlayerNeverMatches() {
        show()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Song 1").runAction("Move down")
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        // The move never arrived (rejected): the player's order wins.
        assertTrue(titleTop(1) < titleTop(2))
    }

    @Test fun tapsInStatusBarStripDoNotFallThrough() {
        var taps = 0
        show(topInsets = WindowInsets(top = 24.dp), below = {
            Box(Modifier.fillMaxSize().clickable { taps++ })
        })
        compose.onRoot().performTouchInput { click(Offset(width / 2f, 4.dp.toPx())) }
        compose.waitForIdle()
        assertEquals(0, taps)
    }

    @Test fun tapsBelowTheQueueStillReachItsRows() {
        // The overlay swallows what falls through, not what a row handles.
        var played: QueueEntry? = null
        compose.setContent {
            UnsaltedTheme {
                QueueContent(
                    uiState = state,
                    onBack = {},
                    onPlay = { played = it },
                    onMove = { _, _ -> },
                    onRemove = {},
                )
            }
        }
        compose.onNodeWithText("Song 2").performTouchInput { click() }
        assertEquals(1, played?.index)
    }

    @Test fun draggingFlagClearsWhenRowLeaves() {
        var dragging = false
        var rowShown by mutableStateOf(true)
        compose.setContent {
            if (rowShown) {
                val tracker = rememberRowDragTracker { dragging = it }
                LaunchedEffect(tracker) { tracker.started() }
            }
        }
        compose.waitForIdle()
        assertTrue(dragging)
        rowShown = false
        compose.waitForIdle()
        assertFalse("the flag stuck after the row left", dragging)
    }

    @Test fun draggingFlagStaysWhenAnotherRowLeaves() {
        var dragging = false
        var otherShown by mutableStateOf(true)
        compose.setContent {
            val tracker = rememberRowDragTracker { dragging = it }
            LaunchedEffect(tracker) { tracker.started() }
            if (otherShown) {
                // A row that never drags reports nothing when it leaves.
                rememberRowDragTracker { dragging = it }
            }
        }
        compose.waitForIdle()
        otherShown = false
        compose.waitForIdle()
        assertTrue(dragging)
    }

    @Test fun trackerFinishedDragDoesNotReportAgainOnLeave() {
        val reports = mutableListOf<Boolean>()
        var rowShown by mutableStateOf(true)
        compose.setContent {
            if (rowShown) {
                val tracker = rememberRowDragTracker { reports += it }
                LaunchedEffect(tracker) {
                    tracker.started()
                    tracker.stopped()
                }
            }
        }
        compose.waitForIdle()
        rowShown = false
        compose.waitForIdle()
        assertEquals(listOf(true, false), reports)
    }
}
