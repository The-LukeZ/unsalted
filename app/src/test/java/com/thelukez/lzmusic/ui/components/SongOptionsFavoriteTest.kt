package com.thelukez.lzmusic.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.thelukez.lzmusic.testing.song
import com.thelukez.lzmusic.ui.detail.TrackRow
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The favorite row at the top of the song options sheet: label by state, toggle, close. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SongOptionsFavoriteTest {
    @get:Rule val compose = createComposeRule()

    private val toggled = mutableListOf<Long>()

    private fun setSongRow(isFavorite: Boolean, withToggle: Boolean = true) {
        compose.setContent {
            CompositionLocalProvider(LocalToggleFavorite provides if (withToggle) ({ toggled += it }) else null) {
                LZMusicTheme {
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
        assertTrue(!sheetShown())
    }

    @Test fun tapOnRemoveTogglesTheSongToo() {
        setSongRow(isFavorite = true)
        compose.onNodeWithText("Remove from favorites").performClick()
        compose.waitForIdle()

        assertEquals(listOf(7L), toggled)
        assertTrue(!sheetShown())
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
                LZMusicTheme {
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
}
