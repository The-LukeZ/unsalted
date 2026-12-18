package com.thelukez.unsalted.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.thelukez.unsalted.data.mediastore.LibraryFilter
import com.thelukez.unsalted.domain.LibraryTab
import com.thelukez.unsalted.domain.LibraryTabOrder
import com.thelukez.unsalted.domain.settings.Appearance
import com.thelukez.unsalted.domain.settings.ThemeMode
import com.thelukez.unsalted.domain.sort.AlbumSortField
import com.thelukez.unsalted.domain.sort.ArtistSortField
import com.thelukez.unsalted.domain.sort.PlaylistSortField
import com.thelukez.unsalted.domain.sort.SongSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.repo(): SettingsRepository = SettingsRepository(dataStore())

    private fun TestScope.dataStore() =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tmp.root, "t.preferences_pb") }

    @Test fun defaultsWhenEmpty() = runTest { assertEquals(LibraryFilter(), repo().libraryFilter.first()) }

    @Test fun persistsValues() = runTest {
        val repo = repo()
        repo.setMinTrackLengthMs(10_000)
        repo.setExcludedFolders(setOf("Ringtones/"))
        assertEquals(LibraryFilter(10_000, setOf("Ringtones/")), repo.libraryFilter.first())
    }

    @Test fun sortDefaultsToFirstFieldAscending() = runTest {
        val repo = repo()
        assertEquals(SortOrder(SongSortField.Title), repo.songSort.first())
        assertEquals(SortOrder(AlbumSortField.Title), repo.albumSort.first())
        assertEquals(SortOrder(ArtistSortField.Name), repo.artistSort.first())
        assertEquals(SortOrder(PlaylistSortField.Name), repo.playlistSort.first())
    }

    @Test fun sortRoundTrips() = runTest {
        val repo = repo()
        repo.setAlbumSort(SortOrder(AlbumSortField.Year, true))
        repo.setSongSort(SortOrder(SongSortField.Duration, true))
        repo.setArtistSort(SortOrder(ArtistSortField.SongCount))
        repo.setPlaylistSort(SortOrder(PlaylistSortField.DateCreated, true))
        assertEquals(SortOrder(AlbumSortField.Year, true), repo.albumSort.first())
        assertEquals(SortOrder(SongSortField.Duration, true), repo.songSort.first())
        assertEquals(SortOrder(ArtistSortField.SongCount), repo.artistSort.first())
        assertEquals(SortOrder(PlaylistSortField.DateCreated, true), repo.playlistSort.first())
    }

    @Test fun sortIsStoredPerTabAsFieldAndDirection() = runTest {
        val dataStore = dataStore()
        SettingsRepository(dataStore).setSongSort(SortOrder(SongSortField.DateAdded, true))
        assertEquals("DateAdded:desc", dataStore.data.first()[stringPreferencesKey("sort_songs")])
        assertEquals(SortOrder(AlbumSortField.Title), SettingsRepository(dataStore).albumSort.first())
    }

    @Test fun storedDateDirectionIsReadExplicitly() = runTest {
        val dataStore = dataStore()
        val repo = SettingsRepository(dataStore)
        // A value stored before date sorts defaulted to newest first: "asc" still means oldest first.
        dataStore.edit { it[stringPreferencesKey("sort_songs")] = "DateAdded:asc" }
        assertEquals(SortOrder(SongSortField.DateAdded, descending = false), repo.songSort.first())
        dataStore.edit { it[stringPreferencesKey("sort_songs")] = "DateAdded:desc" }
        assertEquals(SortOrder(SongSortField.DateAdded, descending = true), repo.songSort.first())
    }

    @Test fun oldestFirstRoundTrips() = runTest {
        val dataStore = dataStore()
        val repo = SettingsRepository(dataStore)
        repo.setPlaylistSort(SortOrder(PlaylistSortField.DateCreated, descending = false))
        assertEquals("DateCreated:asc", dataStore.data.first()[stringPreferencesKey("sort_playlists")])
        assertEquals(SortOrder(PlaylistSortField.DateCreated, descending = false), repo.playlistSort.first())
    }

    @Test fun unknownStoredSortFallsBackToDefault() = runTest {
        val dataStore = dataStore()
        val repo = SettingsRepository(dataStore)
        for (bad in listOf("Bogus:asc", "Duration:sideways", "Duration", "", ":desc")) {
            dataStore.edit { it[stringPreferencesKey("sort_songs")] = bad }
            assertEquals(bad, SortOrder(SongSortField.Title), repo.songSort.first())
        }
    }

    @Test fun tabOrderDefaultsToPlaylistsFirst() = runTest {
        assertEquals(LibraryTabOrder.Default, repo().libraryTabOrder.first())
    }

    @Test fun tabOrderIsStoredByNameAndRoundTrips() = runTest {
        val dataStore = dataStore()
        val order = listOf(LibraryTab.Folders, LibraryTab.Playlists, LibraryTab.Albums, LibraryTab.Artists)
        SettingsRepository(dataStore).setLibraryTabOrder(order)
        assertEquals("Folders,Playlists,Albums,Artists", dataStore.data.first()[stringPreferencesKey("library_tab_order")])
        assertEquals(order, SettingsRepository(dataStore).libraryTabOrder.first())
    }

    @Test fun corruptStoredTabOrderIsRepaired() = runTest {
        val dataStore = dataStore()
        dataStore.edit { it[stringPreferencesKey("library_tab_order")] = "Folders,Radio,Folders" }
        assertEquals(
            listOf(LibraryTab.Folders, LibraryTab.Playlists, LibraryTab.Albums, LibraryTab.Artists),
            SettingsRepository(dataStore).libraryTabOrder.first(),
        )
    }

    @Test fun orderStoredWithTheOldSongsTabLosesOnlyThatTab() = runTest {
        val dataStore = dataStore()
        dataStore.edit { it[stringPreferencesKey("library_tab_order")] = "Artists,Songs,Playlists,Albums,Folders" }
        assertEquals(
            listOf(LibraryTab.Artists, LibraryTab.Playlists, LibraryTab.Albums, LibraryTab.Folders),
            SettingsRepository(dataStore).libraryTabOrder.first(),
        )
    }

    @Test fun fieldOfAnotherTabIsNotAccepted() = runTest {
        val dataStore = dataStore()
        dataStore.edit { it[stringPreferencesKey("sort_albums")] = "Duration:desc" }
        assertEquals(SortOrder(AlbumSortField.Title), SettingsRepository(dataStore).albumSort.first())
    }

    @Test fun appearanceDefaultsToDarkWithoutWallpaperColors() = runTest {
        assertEquals(Appearance(ThemeMode.Dark, false), repo().appearance.first())
    }

    @Test fun themeModeRoundTrips() = runTest {
        val repo = repo()
        repo.setThemeMode(ThemeMode.System)
        repo.setUseWallpaperColors(true)
        assertEquals(Appearance(ThemeMode.System, true), repo.appearance.first())
    }

    @Test fun appearanceIsStoredUnderItsKeys() = runTest {
        val dataStore = dataStore()
        val repo = SettingsRepository(dataStore)
        repo.setThemeMode(ThemeMode.Light)
        repo.setUseWallpaperColors(true)
        val prefs = dataStore.data.first()
        assertEquals("Light", prefs[stringPreferencesKey("theme_mode")])
        assertEquals(true, prefs[booleanPreferencesKey("use_wallpaper_colors")])
    }

    @Test fun unknownStoredThemeReadsAsDark() = runTest {
        val dataStore = dataStore()
        dataStore.edit { it[stringPreferencesKey("theme_mode")] = "Purple" }
        assertEquals(ThemeMode.Dark, SettingsRepository(dataStore).appearance.first().themeMode)
    }

    @Test fun notDueBeforeAWeekAfterInstall() = runTest {
        val repo = repo()
        val day = 24L * 60 * 60 * 1000
        assertEquals(false, repo.tipPromptDue(nowMs = 6 * day, installedMs = 0L))
        assertEquals(true, repo.tipPromptDue(nowMs = 7 * day, installedMs = 0L))
    }

    @Test fun dueAfterAWeekThenNotDueForThirtyDaysAfterMarkShown() = runTest {
        val dataStore = dataStore()
        val repo = SettingsRepository(dataStore)
        val day = 24L * 60 * 60 * 1000
        repo.markTipPromptShown(8 * day)
        assertEquals(8 * day, dataStore.data.first()[longPreferencesKey("tip_last_shown_ms")])
        assertEquals(false, repo.tipPromptDue(nowMs = 37 * day, installedMs = 0L))
        assertEquals(true, repo.tipPromptDue(nowMs = 38 * day, installedMs = 0L))
    }
}
