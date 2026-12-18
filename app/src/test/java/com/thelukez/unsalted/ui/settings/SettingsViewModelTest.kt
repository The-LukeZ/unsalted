package com.thelukez.unsalted.ui.settings

import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.domain.LibraryTab
import com.thelukez.unsalted.domain.LibraryTabOrder
import com.thelukez.unsalted.domain.settings.ThemeMode
import com.thelukez.unsalted.testing.FakeLibraryRepository
import com.thelukez.unsalted.testing.InMemoryPreferencesDataStore
import com.thelukez.unsalted.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val settings = SettingsRepository(InMemoryPreferencesDataStore())
    private val library = FakeLibraryRepository()
    // Lazy: the rule sets Dispatchers.Main after the test class is built, and viewModelScope needs it.
    private val vm by lazy { SettingsViewModel(settings, library) }

    @Test fun addExcludedFolderStoresRelativePathWithSlash() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        vm.addExcludedFolder("Music/WhatsApp")
        advanceUntilIdle()
        assertEquals(setOf("Music/WhatsApp/"), settings.libraryFilter.first().excludedFolders)
        assertEquals(listOf("Music/WhatsApp/"), vm.uiState.value.excludedFolders)
    }

    @Test fun addingTheSameFolderTwiceKeepsOne() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        vm.addExcludedFolder("Music/WhatsApp/")
        advanceUntilIdle()
        vm.addExcludedFolder("Music/WhatsApp")
        advanceUntilIdle()
        assertEquals(listOf("Music/WhatsApp/"), vm.uiState.value.excludedFolders)
    }

    @Test fun removeExcludedFolderDropsIt() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        vm.addExcludedFolder("Music/B/")
        vm.addExcludedFolder("Music/a/")
        advanceUntilIdle()
        assertEquals(listOf("Music/a/", "Music/B/"), vm.uiState.value.excludedFolders)
        vm.removeExcludedFolder("Music/a/")
        advanceUntilIdle()
        assertEquals(listOf("Music/B/"), vm.uiState.value.excludedFolders)
        assertEquals(setOf("Music/B/"), settings.libraryFilter.first().excludedFolders)
    }

    @Test fun filterChangesRequestASync() = runTest(main.dispatcher) {
        vm.setMinTrackLength(10_000L)
        advanceUntilIdle()
        vm.addExcludedFolder("Music/A")
        advanceUntilIdle()
        vm.removeExcludedFolder("Music/A/")
        advanceUntilIdle()
        assertEquals(3, library.syncRequests)
    }

    @Test fun rescanStartsAFullRescan() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.rescan()
        assertEquals(1, library.rescanRequests)
    }

    @Test fun rescanDisabledWhileSyncing() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        library.syncing.value = true
        // Waits for the state to catch up, however many hops that takes.
        assertEquals(true, vm.uiState.first { it.isSyncing }.isSyncing)
        vm.rescan()
        assertEquals(0, library.rescanRequests)
    }

    @Test fun minTrackLengthIsStored() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        vm.setMinTrackLength(60_000L)
        advanceUntilIdle()
        assertEquals(60_000L, settings.libraryFilter.first().minDurationMs)
        assertEquals(60_000L, vm.uiState.value.minTrackLengthMs)
    }

    @Test fun tabOrderIsStored() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(LibraryTabOrder.Default, vm.uiState.value.tabOrder)
        val order = listOf(LibraryTab.Artists, LibraryTab.Playlists, LibraryTab.Albums, LibraryTab.Folders)
        vm.setTabOrder(order)
        advanceUntilIdle()
        assertEquals(order, settings.libraryTabOrder.first())
        assertEquals(order, vm.uiState.value.tabOrder)
    }

    @Test fun appearanceIsStored() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.uiState.collect {} }
        vm.setThemeMode(ThemeMode.Light)
        vm.setUseWallpaperColors(true)
        advanceUntilIdle()
        assertEquals(ThemeMode.Light, vm.uiState.value.appearance.themeMode)
        assertEquals(true, vm.uiState.value.appearance.useWallpaperColors)
    }
}
