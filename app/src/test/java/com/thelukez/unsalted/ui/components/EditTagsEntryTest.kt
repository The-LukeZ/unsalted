package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.thelukez.unsalted.testing.song
import com.thelukez.unsalted.ui.player.NowPlayingSheet
import com.thelukez.unsalted.ui.tags.TagEditDrafts
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

/**
 * The ways into the tag editor: the song options row, the app-root opener with its 500 song limit, the Now Playing row.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditTagsEntryTest {
    @get:Rule val compose = createComposeRule()

    private val drafts = TagEditDrafts()
    private val opened = mutableListOf<Long>()

    @Test fun editTagsRowOpensEditorWithSongId() {
        // The real app-root provider: the row hands it the song ID, it stores a draft and opens the editor.
        compose.setContent {
            ProvideEditTags(openEditor = { opened += it }, viewModel = EditTagsViewModel(drafts)) {
                UnsaltedTheme {
                    SongRow(
                        song = song(7, title = "Hold Me"),
                        onClick = {},
                        onAddToQueue = {},
                        modifier = Modifier.testTag("row"),
                    )
                }
            }
        }
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Edit tags").performClick()
        compose.waitForIdle()

        assertEquals(1, opened.size)
        assertEquals(listOf(7L), drafts.get(opened.single()))
        assertTrue(compose.onAllNodesWithText("Add to queue").fetchSemanticsNodes().isEmpty())
    }

    @Test fun editTagsRowSitsBelowAddToPlaylistAndIsHiddenWithoutAnOpener() {
        compose.setContent {
            CompositionLocalProvider(LocalEditTags provides { }) {
                UnsaltedTheme {
                    SongRow(
                        song = song(7),
                        onClick = {},
                        onAddToQueue = {},
                        modifier = Modifier.testTag("row"),
                    )
                }
            }
        }
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        val playlistTop = compose.onNodeWithText("Add to playlist").fetchSemanticsNode().boundsInRoot.top
        val editTop = compose.onNodeWithText("Edit tags").fetchSemanticsNode().boundsInRoot.top
        assertTrue(playlistTop < editTop)
    }

    @Test fun songOptionsHaveNoEditRowWithoutAnOpener() {
        compose.setContent {
            UnsaltedTheme {
                SongRow(song = song(7), onClick = {}, onAddToQueue = {}, modifier = Modifier.testTag("row"))
            }
        }
        compose.onNodeWithTag("row").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onNodeWithText("Add to playlist").assertExists()
        compose.onAllNodesWithText("Edit tags").assertCountEquals(0)
    }

    private fun setOpenerWith(ids: List<Long>) {
        compose.setContent {
            ProvideEditTags(openEditor = { opened += it }, viewModel = EditTagsViewModel(drafts)) {
                Column {
                    val editTags = LocalEditTags.current!!
                    Button(onClick = { editTags(ids) }) { Text("Go") }
                }
            }
        }
        compose.onNodeWithText("Go").performClick()
        compose.waitForIdle()
    }

    @Test fun editTagsOverLimitShowsToastAndDoesNotNavigate() {
        setOpenerWith((1L..501L).toList())

        assertTrue(opened.isEmpty())
        assertEquals("At most 500 songs can be edited at once", ShadowToast.getTextOfLatestToast())
    }

    @Test fun exactlyTheLimitOpensTheEditorWithoutAToast() {
        val ids = (1L..500L).toList()
        setOpenerWith(ids)

        assertEquals(1, opened.size)
        assertEquals(ids, drafts.get(opened.single()))
        assertNull(ShadowToast.getLatestToast())
    }

    private fun setNowPlayingSheet(
        onEditTags: (() -> Unit)? = null,
        onGoToAlbum: (() -> Unit)? = {},
        onGoToArtist: (() -> Unit)? = {},
    ) {
        compose.setContent {
            UnsaltedTheme {
                NowPlayingSheet(
                    onEqualizer = {},
                    onSleepTimer = {},
                    onAddToPlaylist = null,
                    onEditTags = onEditTags,
                    onGoToAlbum = onGoToAlbum,
                    onGoToArtist = onGoToArtist,
                    onShare = {},
                    showClearQueue = false,
                    onClearQueue = {},
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun nowPlayingRowHiddenForNonLibraryItem() {
        // PlayerLayer passes null when the current item has no library song (the same rule as Add to playlist).
        setNowPlayingSheet(onEditTags = null)

        compose.onNodeWithText("Share").assertExists()
        compose.onAllNodesWithText("Edit tags").assertCountEquals(0)
    }

    @Test fun goToAlbumHiddenForNonLibraryItem() {
        // PlayerLayer passes null for both when the current item has no library song.
        setNowPlayingSheet(onGoToAlbum = null, onGoToArtist = null)

        compose.onNodeWithText("Share").assertExists()
        compose.onAllNodesWithText("Go to album").assertCountEquals(0)
        compose.onAllNodesWithText("Go to artist").assertCountEquals(0)
    }

    @Test fun goToAlbumShownForLibraryItem() {
        var album = 0
        setNowPlayingSheet(onGoToAlbum = { album++ })
        // A row runs its action once the sheet has slid out.
        compose.onNodeWithText("Go to album").performClick()
        compose.waitForIdle()
        assertEquals(1, album)
    }

    @Test fun goToArtistShownForLibraryItem() {
        var artist = 0
        setNowPlayingSheet(onGoToArtist = { artist++ })
        compose.onNodeWithText("Go to artist").performClick()
        compose.waitForIdle()
        assertEquals(1, artist)
    }

    @Test fun nowPlayingRowShownForLibraryItem() {
        var taps = 0
        setNowPlayingSheet(onEditTags = { taps++ })
        compose.onNodeWithText("Edit tags").performClick()
        // The row runs its action once the sheet has slid out.
        compose.waitForIdle()

        assertEquals(1, taps)
    }
}
