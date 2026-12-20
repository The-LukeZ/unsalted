package com.thelukez.unsalted.ui.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.thelukez.unsalted.testing.song
import com.thelukez.unsalted.ui.components.RowSelection
import com.thelukez.unsalted.ui.components.SongRow
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrackRowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun threeDigitTrackNumberStaysOnOneLineAtLargestFont() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                UnsaltedTheme { TrackRow(song(1, trackNumber = 100), onClick = {}, onAddToQueue = {}) }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        val read = compose.onNodeWithText("100").fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        assertTrue(read)
        assertEquals(1, layouts.single().lineCount)
    }

    @Test fun favoriteMarkerShowsOnlyForFavorites() {
        compose.setContent {
            UnsaltedTheme {
                TrackRow(song(1), onClick = {}, onAddToQueue = {}, isFavorite = true)
            }
        }
        compose.onNodeWithContentDescription("Favorite").assertIsDisplayed()
    }

    @Test fun noFavoriteMarkerByDefault() {
        compose.setContent {
            UnsaltedTheme { TrackRow(song(1), onClick = {}, onAddToQueue = {}) }
        }
        compose.onNodeWithText("Song 1").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Favorite").assertCountEquals(0)
    }

    @Test fun songRowShowsMarkerOnlyForFavorites() {
        compose.setContent {
            UnsaltedTheme {
                Column {
                    SongRow(song(1), onClick = {}, onAddToQueue = {}, isFavorite = true)
                    SongRow(song(2), onClick = {}, onAddToQueue = {})
                }
            }
        }
        compose.onAllNodesWithContentDescription("Favorite").assertCountEquals(1)
    }

    @Test fun tapTogglesInSelectionMode() {
        var toggled = 0
        var plays = 0
        compose.setContent {
            UnsaltedTheme {
                TrackRow(
                    song(1),
                    onClick = { plays++ },
                    onAddToQueue = {},
                    selection = RowSelection(selected = false, onToggle = { toggled++ }),
                )
            }
        }
        compose.onNodeWithText("Song 1").performClick()
        assertEquals(1, toggled)
        assertEquals(0, plays)
    }

    @Test fun selectedRowAnnouncesCheckedState() {
        compose.setContent {
            UnsaltedTheme {
                TrackRow(song(1), onClick = {}, onAddToQueue = {}, selection = RowSelection(selected = true, onToggle = {}))
            }
        }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
    }

    @Test fun tapPlaysOutsideSelectionMode() {
        var plays = 0
        compose.setContent {
            UnsaltedTheme { TrackRow(song(1), onClick = { plays++ }, onAddToQueue = {}) }
        }
        compose.onNodeWithText("Song 1").performClick()
        assertEquals(1, plays)
    }
}
