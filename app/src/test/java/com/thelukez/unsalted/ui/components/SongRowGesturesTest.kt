package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.up
import com.thelukez.unsalted.testing.song
import com.thelukez.unsalted.ui.detail.TrackRow
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A song row opens its options sheet on long-press and keeps tap, swipe-to-queue and the pager working. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SongRowGesturesTest {
    @get:Rule val compose = createComposeRule()

    private var plays = 0
    private var adds = 0
    private val albums = mutableListOf<Long>()
    private val artists = mutableListOf<String>()
    private val haptics = mutableListOf<HapticFeedbackType>()

    private val recordingHaptic = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            haptics += hapticFeedbackType
        }
    }

    private fun setSongRow(withAlbum: Boolean = true, withArtist: Boolean = true) {
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides recordingHaptic) {
                UnsaltedTheme {
                    SongRow(
                        song = song(7, title = "Hold Me", artist = "The Holders", albumId = 5),
                        onClick = { plays++ },
                        onAddToQueue = { adds++ },
                        modifier = Modifier.testTag("row"),
                        onOpenAlbum = if (withAlbum) ({ albums += it }) else null,
                        onOpenArtist = if (withArtist) ({ artists += it }) else null,
                    )
                }
            }
        }
    }

    private fun sheetShown(): Boolean =
        compose.onAllNodesWithText("Add to queue").fetchSemanticsNodes().isNotEmpty()

    @Test fun longPressOpensSheetWithTitleArtistAndFourActions() {
        setSongRow()
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onAllNodesWithText("Hold Me").assertCountEquals(2) // row + sheet header
        compose.onAllNodesWithText("The Holders").assertCountEquals(1) // row subtitle is "artist - album"
        compose.onNodeWithText("Add to queue").assertIsDisplayed()
        compose.onNodeWithText("Share").assertExists()
        compose.onNodeWithText("Go to album").assertExists()
        compose.onNodeWithText("Go to artist").assertExists()
        assertEquals(0, plays)
        assertEquals(0, adds)
    }

    @Test fun longPressGivesOneLongPressHaptic() {
        setSongRow()
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        assertEquals(listOf(HapticFeedbackType.LongPress), haptics)
    }

    @Test fun tapPlaysAndDoesNotOpenTheSheet() {
        setSongRow()
        compose.onNodeWithTag("row").performClick()
        compose.waitForIdle()

        assertEquals(1, plays)
        assertFalse(sheetShown())
    }

    @Test fun swipeRightAddsAndDoesNotOpenTheSheet() {
        setSongRow()
        compose.onNodeWithTag("row").performTouchInput { swipeRight() }
        compose.waitForIdle()

        assertEquals(1, adds)
        assertEquals(0, plays)
        assertFalse(sheetShown())
    }

    @Test fun slowSwipeRightPastLongPressTimeoutDoesNotOpenTheSheet() {
        setSongRow()
        compose.onNodeWithTag("row").performTouchInput {
            down(Offset(10f, centerY))
            moveBy(Offset(width * 0.5f, 0f), delayMillis = 100)
            advanceEventTime(800)
            up()
        }
        compose.waitForIdle()

        assertFalse(sheetShown())
        assertEquals(0, plays)
        assertTrue(HapticFeedbackType.LongPress !in haptics)
    }

    @Test fun slowVerticalScrollDoesNotOpenTheSheet() {
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides recordingHaptic) {
                UnsaltedTheme {
                    LazyColumn(Modifier.testTag("list")) {
                        items((1L..30L).toList()) { id ->
                            SongRow(song(id), onClick = { plays++ }, onAddToQueue = { adds++ })
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("list").performTouchInput {
            down(Offset(centerX, height * 0.8f))
            moveBy(Offset(0f, -height * 0.3f), delayMillis = 100)
            advanceEventTime(800)
            up()
        }
        compose.waitForIdle()

        assertFalse(sheetShown())
        assertEquals(0, plays)
        assertTrue(HapticFeedbackType.LongPress !in haptics)
    }

    @Test fun pagerSwipeLeftOverARowSwitchesPageWithoutTheSheet() {
        var page = 0
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides recordingHaptic) {
                UnsaltedTheme {
                    val state = rememberPagerState { 2 }
                    page = state.currentPage
                    HorizontalPager(state, Modifier.testTag("pager")) {
                        Column {
                            SongRow(song(1), onClick = { plays++ }, onAddToQueue = { adds++ })
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("pager").performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(1, page)
        assertFalse(sheetShown())
        assertEquals(0, adds)
        assertEquals(0, plays)
    }

    @Test fun moreOptionsButtonIsGone() {
        setSongRow()
        compose.onAllNodesWithContentDescription("More options").assertCountEquals(0)
    }

    @Test fun rowExposesLongClickLabelAndKeepsTheQueueAction() {
        setSongRow()
        val rowConfig = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
            .fetchSemanticsNode().config
        assertEquals("Song options", rowConfig[SemanticsActions.OnLongClick].label)
        assertTrue(rowConfig[SemanticsActions.CustomActions].any { it.label == "Add to queue" })
    }

    @Test fun sheetOmitsGoToAlbumWhenNotAvailable() {
        setSongRow(withAlbum = false)
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onAllNodesWithText("Go to album").assertCountEquals(0)
        compose.onNodeWithText("Go to artist").assertExists()
    }

    @Test fun sheetOmitsGoToArtistWhenNotAvailable() {
        setSongRow(withArtist = false)
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onAllNodesWithText("Go to artist").assertCountEquals(0)
        compose.onNodeWithText("Go to album").assertExists()
    }

    @Test fun addToQueueActionAddsAndClosesTheSheet() {
        setSongRow()
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Add to queue").performClick()
        compose.waitForIdle()

        assertEquals(1, adds)
        assertEquals(0, plays)
        assertFalse(sheetShown())
    }

    @Test fun goToAlbumAndArtistNavigateAndCloseTheSheet() {
        setSongRow()
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Go to album").performClick()
        compose.waitForIdle()

        assertEquals(listOf(5L), albums)
        assertFalse(sheetShown())

        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Go to artist").performClick()
        compose.waitForIdle()

        assertEquals(listOf("the holders"), artists)
        assertFalse(sheetShown())
    }

    @Test fun trackRowLongPressOpensTheSheetAndHasNoMoreOptionsButton() {
        compose.setContent {
            UnsaltedTheme {
                TrackRow(
                    song(3, title = "Track Three", artist = "Band"),
                    onClick = { plays++ },
                    onAddToQueue = { adds++ },
                    modifier = Modifier.testTag("track"),
                    onOpenArtist = { artists += it },
                )
            }
        }
        compose.onAllNodesWithContentDescription("More options").assertCountEquals(0)
        compose.onNodeWithTag("track").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onNodeWithText("Add to queue").assertIsDisplayed()
        compose.onNodeWithText("Share").assertExists()
        compose.onNodeWithText("Go to artist").assertExists()
        compose.onAllNodesWithText("Go to album").assertCountEquals(0)
        assertEquals(0, plays)
    }

    @Test fun trackRowTapPlaysAndSwipeAddsWithoutTheSheet() {
        compose.setContent {
            UnsaltedTheme {
                TrackRow(
                    song(3),
                    onClick = { plays++ },
                    onAddToQueue = { adds++ },
                    modifier = Modifier.testTag("track"),
                )
            }
        }
        compose.onNodeWithTag("track").performClick()
        compose.waitForIdle()
        assertEquals(1, plays)

        compose.onNodeWithTag("track").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1, adds)
        assertFalse(sheetShown())
    }
}
