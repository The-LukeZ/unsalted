package com.thelukez.lzmusic.ui.library

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsEnabled
import com.thelukez.lzmusic.data.repository.SettingsRepository
import com.thelukez.lzmusic.testing.FakeFavoritesRepository
import com.thelukez.lzmusic.testing.FakeLibraryRepository
import com.thelukez.lzmusic.testing.FakePlayerConnection
import com.thelukez.lzmusic.testing.FakePlaylistRepository
import com.thelukez.lzmusic.testing.InMemoryPreferencesDataStore
import com.thelukez.lzmusic.testing.song
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryScreenTopBarTest {
    @get:Rule val compose = createComposeRule()

    private var settingsOpened = 0

    private fun setScreen() {
        // A song keeps the empty-library message away, so the pager (and its tabs) is on screen.
        val library = FakeLibraryRepository().apply { songsFlow.value = listOf(song(1)) }
        val vm = LibraryViewModel(
            library,
            FakePlayerConnection(),
            FakeFavoritesRepository(),
            FakePlaylistRepository(),
            SettingsRepository(InMemoryPreferencesDataStore()),
            Dispatchers.Unconfined,
        )
        compose.setContent {
            LZMusicTheme {
                LibraryScreen(
                    onOpenAlbum = {},
                    onOpenArtist = {},
                    onOpenFolder = {},
                    onOpenPlaylist = {},
                    onOpenSearch = {},
                    onOpenSettings = { settingsOpened++ },
                    miniPlayerSpace = 0.dp,
                    onBottomBarHeightChange = {},
                    viewModel = vm,
                )
            }
        }
    }

    private fun topBarActions() =
        compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(LibraryTopBarTag)))

    @Test
    fun playlistsTabShowsFabAndNoMoreThanThreeTopBarActions() {
        setScreen()
        compose.waitForIdle()
        // Playlists is the first tab: search, sort and the cogwheel, plus the Add playlist FAB below the bar.
        compose.onNodeWithContentDescription("New playlist").assertExists()
        topBarActions().assertCountEquals(3)
        compose.onAllNodesWithContentDescription("New playlist").assertCountEquals(1)

        compose.onNodeWithText("Albums").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("New playlist").assertCountEquals(0)
        topBarActions().assertCountEquals(3)
    }

    @Test
    fun cogwheelOpensSettings() {
        setScreen()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Settings").assertIsEnabled().performClick()
        assertEquals(1, settingsOpened)
    }
}
