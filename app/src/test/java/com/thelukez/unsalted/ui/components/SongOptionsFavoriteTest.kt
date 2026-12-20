package com.thelukez.unsalted.ui.components

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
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
import org.robolectric.shadows.ShadowToast

/** The favorite row at the top of the song options sheet: label by state, toggle, close. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SongOptionsFavoriteTest {
    @get:Rule val compose = createComposeRule()

    private val toggled = mutableListOf<Long>()

    private fun setSongRow(isFavorite: Boolean, withToggle: Boolean = true) {
        compose.setContent {
            CompositionLocalProvider(LocalToggleFavorite provides if (withToggle) ({ toggled += it }) else null) {
                UnsaltedTheme {
                    SongRow(
                        song = song(7, title = "Hold Me"),
                        onClick = {},
                        onAddToQueue = {},
                        modifier = Modifier.testTag("row"),
                        isFavorite = isFavorite,
                    )
                }
            }
        }
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun sheetShown(): Boolean =
        compose.onAllNodesWithText("Add to queue").fetchSemanticsNodes().isNotEmpty()

    private fun top(text: String): Float =
        compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test fun nonFavoriteShowsAddToFavoritesAboveEveryOtherRow() {
        setSongRow(isFavorite = false)

        compose.onNodeWithText("Add to favorites").assertExists()
        compose.onAllNodesWithText("Remove from favorites").assertCountEquals(0)
        assertTrue(top("Add to favorites") < top("Add to queue"))
        assertTrue(top("Add to favorites") < top("Add to playlist"))
    }

    @Test fun favoriteShowsRemoveFromFavorites() {
        setSongRow(isFavorite = true)

        compose.onNodeWithText("Remove from favorites").assertExists()
        compose.onAllNodesWithText("Add to favorites").assertCountEquals(0)
        assertTrue(top("Remove from favorites") < top("Add to queue"))
    }

    @Test fun tapTogglesTheSongAndClosesTheSheet() {
        setSongRow(isFavorite = false)
        compose.onNodeWithText("Add to favorites").performClick()
        compose.waitForIdle()

        assertEquals(listOf(7L), toggled)
        assertFalse(sheetShown())
    }

    @Test fun tapOnRemoveTogglesTheSongToo() {
        setSongRow(isFavorite = true)
        compose.onNodeWithText("Remove from favorites").performClick()
        compose.waitForIdle()

        assertEquals(listOf(7L), toggled)
        assertFalse(sheetShown())
    }

    @Test fun withoutAToggleTheRowIsHidden() {
        setSongRow(isFavorite = false, withToggle = false)

        assertTrue(sheetShown())
        compose.onAllNodesWithText("Add to favorites").assertCountEquals(0)
        compose.onAllNodesWithText("Remove from favorites").assertCountEquals(0)
    }

    @Test fun trackRowSheetHasTheFavoriteRowToo() {
        compose.setContent {
            val toggle: (Long) -> Unit = { toggled += it }
            CompositionLocalProvider(LocalToggleFavorite provides toggle) {
                UnsaltedTheme {
                    TrackRow(
                        song(3),
                        onClick = {},
                        onAddToQueue = {},
                        modifier = Modifier.testTag("track"),
                        isFavorite = true,
                    )
                }
            }
        }
        compose.onNodeWithTag("track").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Remove from favorites").performClick()
        compose.waitForIdle()

        assertEquals(listOf(3L), toggled)
    }

    @Test fun optionsSheetSurvivesRotation() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            UnsaltedTheme {
                SongRow(
                    song = song(7, title = "Hold Me"),
                    onClick = {},
                    onAddToQueue = {},
                    modifier = Modifier.testTag("row"),
                )
            }
        }
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        assertTrue(sheetShown())

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertTrue(sheetShown())
    }

    @Test fun headerHasHeadingSemantics() {
        setSongRow(isFavorite = false)

        compose.onNode(isHeading() and hasText("Hold Me")).assertExists()
    }

    @Test fun queuedToastSharedHelper() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        showAddedToQueueToast(context)
        assertEquals("Added to queue", ShadowToast.getTextOfLatestToast())
        ShadowToast.reset()

        var adds = 0
        compose.setContent {
            UnsaltedTheme {
                SongRow(
                    song = song(7, title = "Hold Me"),
                    onClick = {},
                    onAddToQueue = { adds++ },
                    modifier = Modifier.testTag("row"),
                )
            }
        }
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Add to queue").performClick()
        compose.waitForIdle()
        assertEquals(1, adds)
        assertEquals("Added to queue", ShadowToast.getTextOfLatestToast())
    }
}
