package com.thelukez.unsalted.ui.components

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.thelukez.unsalted.domain.model.Song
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

/** The shared multi-select wiring: back handling, the top bar swap and the optional action rows. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SelectionChromeTest {
    @get:Rule val compose = createComposeRule()

    private val songs = listOf(song(1, title = "One"), song(2, title = "Two"))
    private lateinit var chrome: SelectionChrome
    private lateinit var dispatcher: OnBackPressedDispatcher
    private val edited = mutableListOf<List<Song>>()

    private fun setChrome(onEditTags: ((List<Song>) -> Unit)? = null) {
        compose.setContent {
            UnsaltedTheme {
                dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
                chrome = rememberSelectionChrome(
                    songs = songs,
                    onPlay = {},
                    onAddToQueue = {},
                    onEditTags = onEditTags,
                )
                Column {
                    chrome.TopBar { Text("Normal bar") }
                    chrome.BottomBar()
                }
            }
        }
    }

    @Test
    fun backClearsSelection() {
        setChrome()
        compose.runOnIdle { chrome.selection.start(1) }
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.runOnIdle { assertFalse(chrome.selection.isActive) }
    }

    @Test
    fun topBarSwapsWhileActive() {
        setChrome()
        compose.onNodeWithText("Normal bar").assertExists()
        compose.onAllNodesWithText("1 selected").assertCountEquals(0)

        compose.runOnIdle { chrome.selection.start(1) }
        compose.onNodeWithText("1 selected").assertExists()
        compose.onAllNodesWithText("Normal bar").assertCountEquals(0)

        compose.onNodeWithContentDescription("Select all").performClick()
        compose.onNodeWithText("2 selected").assertExists()

        compose.onNodeWithContentDescription("Cancel selection").performClick()
        compose.onNodeWithText("Normal bar").assertExists()
        compose.runOnIdle { assertFalse(chrome.selection.isActive) }
    }

    @Test
    fun editTagsHiddenWhenNull() {
        setChrome()
        compose.runOnIdle { chrome.selection.start(1) }
        compose.onNodeWithContentDescription("Play").assertExists()
        compose.onAllNodesWithContentDescription("Edit tags").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Remove from playlist").assertCountEquals(0)
    }

    @Test
    fun editTagsShownAndGetsSelectedSongsInListOrder() {
        setChrome(onEditTags = { edited += it })
        compose.runOnIdle {
            chrome.selection.start(2)
            chrome.selection.toggle(1)
        }
        compose.onNodeWithContentDescription("Edit tags").performClick()
        compose.runOnIdle {
            assertEquals(listOf(listOf(1L, 2L)), edited.map { list -> list.map { it.id } })
            assertTrue(chrome.selection.isActive)
        }
    }

    @Test
    fun bottomBarHiddenWhileInactive() {
        setChrome()
        compose.onAllNodesWithContentDescription("Play").assertCountEquals(0)
    }
}
